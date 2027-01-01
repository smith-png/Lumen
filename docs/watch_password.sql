-- Watch together password. Run once in the Supabase SQL editor.
-- Set your own password on the LAST line before running. Never commit it.
create extension if not exists pgcrypto with schema extensions;
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;

create table if not exists private.watch_secret (
  id boolean primary key default true check (id),
  hash text not null
);
create table if not exists private.watch_rooms (
  code text primary key,
  expires_at timestamptz not null
);

create or replace function public.check_watch_password(pass text)
returns boolean language sql security definer set search_path = '' as $$
  select exists (select 1 from private.watch_secret s
                 where s.hash = extensions.crypt(pass, s.hash));
$$;

-- 'ok', 'wrong' (password) or 'taken' (code in use). Rooms last 12 hours.
create or replace function public.create_watch_room(pass text, room_code text)
returns text language plpgsql security definer set search_path = '' as $$
begin
  if not public.check_watch_password(pass) then return 'wrong'; end if;
  if room_code is null or room_code !~ '^[A-HJ-NP-Z2-9]{6}$' then return 'taken'; end if;
  delete from private.watch_rooms where expires_at < now();
  insert into private.watch_rooms values (room_code, now() + interval '12 hours')
    on conflict (code) do nothing;
  if not found then return 'taken'; end if;
  return 'ok';
end $$;

create or replace function public.watch_room_open(topic text)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from private.watch_rooms r
                 where 'watch-' || r.code = topic and r.expires_at > now());
$$;

revoke all on function public.check_watch_password(text),
  public.create_watch_room(text, text), public.watch_room_open(text) from public;
grant execute on function public.check_watch_password(text),
  public.create_watch_room(text, text), public.watch_room_open(text) to anon, authenticated;

drop policy if exists "watch receive" on realtime.messages;
create policy "watch receive" on realtime.messages for select to anon, authenticated
  using (realtime.messages.extension = 'broadcast'
         and public.watch_room_open((select realtime.topic())));
drop policy if exists "watch send" on realtime.messages;
create policy "watch send" on realtime.messages for insert to anon, authenticated
  with check (realtime.messages.extension = 'broadcast'
              and public.watch_room_open((select realtime.topic())));

create or replace function private.set_watch_password(pass text)
returns text language plpgsql set search_path = '' as $$
begin
  if pass is null or length(pass) < 12 then
    raise exception 'Use at least 12 characters';
  end if;
  insert into private.watch_secret (id, hash)
    values (true, extensions.crypt(pass, extensions.gen_salt('bf', 10)))
    on conflict (id) do update set hash = excluded.hash;
  return 'Password set';
end $$;

-- Put your password between the quotes (12 or more characters).
select private.set_watch_password('');
