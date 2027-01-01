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

-- Room link log: who made each room, and whether it is still running.
alter table public.watch_links
  add column if not exists creator text,
  add column if not exists seen_at timestamptz,
  add column if not exists ended_at timestamptz;

-- 'ok', 'wrong' (password) or 'taken' (code in use). Rooms last 12 hours.
drop function if exists public.create_watch_room(text, text);
create or replace function public.create_watch_room(pass text, room_code text, creator text default null)
returns text language plpgsql security definer set search_path = '' as $$
begin
  if not public.check_watch_password(pass) then return 'wrong'; end if;
  if room_code is null or room_code !~ '^[A-HJ-NP-Z2-9]{6}$' then return 'taken'; end if;
  delete from private.watch_rooms where expires_at < now();
  insert into private.watch_rooms values (room_code, now() + interval '12 hours')
    on conflict (code) do nothing;
  if not found then return 'taken'; end if;
  insert into public.watch_links (code, creator, seen_at)
    values (room_code, nullif(left(btrim(creator), 40), ''), now());
  return 'ok';
end $$;

-- The host checks in every 5 minutes.
create or replace function public.touch_watch_room(pass text, room_code text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not public.check_watch_password(pass) then return; end if;
  update public.watch_links l set seen_at = now()
    where l.code = room_code and l.ended_at is null and l.created_at > now() - interval '12 hours';
end $$;

-- Ends the log entry and closes the room to new joins.
create or replace function public.end_watch_room(pass text, room_code text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not public.check_watch_password(pass) then return; end if;
  update public.watch_links l set ended_at = now()
    where l.code = room_code and l.ended_at is null and l.created_at > now() - interval '12 hours';
  delete from private.watch_rooms r where r.code = room_code;
end $$;

create or replace function public.watch_room_open(topic text)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from private.watch_rooms r
                 where 'watch-' || r.code = topic and r.expires_at > now());
$$;

revoke all on function public.check_watch_password(text),
  public.create_watch_room(text, text, text), public.touch_watch_room(text, text),
  public.end_watch_room(text, text), public.watch_room_open(text) from public;
grant execute on function public.check_watch_password(text),
  public.create_watch_room(text, text, text), public.touch_watch_room(text, text),
  public.end_watch_room(text, text), public.watch_room_open(text) to anon, authenticated;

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
