# Lumen Notes: build plan

Prepared for Smit · 27 December 2026 · Planning only, no code until a batch is approved

## Goal

One place in Lumen to read PDFs, write by hand and in Markdown, link it all together, revise it, and keep a video or song playing alongside. Obsidian’s look, Lumen’s fonts and accent. Target device: OnePlus Pad 2 with the OnePlus Stylo (2nd gen).

## What you get

| Area | Features |
| --- | --- |
| Library | Icon rail, folder tree, tabs, find-or-create search, recents, favourites, trash, grid or list |
| Markdown | Live preview, headings, lists, checklists, tables, callouts, images, tags, formatting toolbar |
| Linking | \[\[note\]\] links with suggestions, links to a PDF page, sticky note or video time, backlinks panel, unlinked mentions |
| PDFs | Import, highlights that snap to text, handwriting on top, contents and page thumbnails, search, export |
| Sticky notes | Pinned to an exact spot on a PDF page or handwritten page, collapsible, linkable |
| Handwriting | Full-screen pages, paper templates, covers, pen, highlighter, stroke and partial erasers, lasso, undo |
| Neatening | Stroke smoothing, hold to snap lines and shapes, optional handwriting-to-text |
| Revision | Masking tape, flashcards, review schedule, highlight and sticky note digest |
| Media | Note beside player, timestamp links, save a video frame and draw on it |

## Phone and tablet

Phones get a smaller feature set, decided 27 December 2026. The full plan above applies to tablets.

| Phone feature | What it includes | Batch |
| --- | --- | --- |
| Simple notes | Google Keep style: cards in grid or list, search bar, add button, text and checklists, labels, archive, deleted | 1 |
| PDFs | Import and view, contents and page search | 4 |
| Simple annotation | Highlight, pen with finger or stylus, eraser, undo | 4 |
| Export | Annotated copy of the PDF | 4 |

- Not on phones: backlinks panel, full-screen handwritten notebooks, sticky notes, lasso and shape tools, split view with media, revision tools.
- Assumed: a phone opens tablet-made notes without losing anything, and shows handwriting and sticky notes read-only.
- Assumed: layout follows screen width, so an unfolded foldable gets the tablet set.
- Notes do not sync between devices, because cloud sync is not planned.
- Open: are reminders wanted on phones?

## How it works

- **Your files stay yours.** Typed notes are plain .md files. Handwriting, highlights and sticky notes are saved in a companion file, so the original PDF is never changed. Export makes an annotated copy.
- **Links** are indexed on the tablet, so backlinks work offline.
- **Pen input** uses Google’s Jetpack Ink library, which has a stable 1.0 release. Its partial eraser is still experimental.
- **PDFs** use Google’s Jetpack PDF library, which is in beta. It offers text-snapping highlights, but we must test this on your tablet before relying on it. It needs Android 9 or later, while Lumen supports Android 8, so PDF notes would be hidden on Android 8.
- **Handwriting beautification** means smoother, steadier strokes. It will not redraw your letters in a neater style. Converting handwriting to typed text is possible offline with Google’s ML Kit after a model download of about 20 MB per language.

## Batches

Each batch is one update.zip. You run Build Check, try it on the tablet, and approve the next.

### Batch 0: groundwork and risk test

- Run Build Check on the current app and fix any errors.
- Small test screen: open a PDF, snap a highlight to text, write with the stylus.
- **Pass when** highlights snap correctly, writing feels immediate and your palm leaves no marks. If it fails, we pick another PDF approach before building further.

### Batch 1: library and Markdown

- Obsidian-style shell, folders, tabs, search, trash.
- Markdown editor with live preview and autosave.
- Backup and restore include notes.
- **Check:** notes survive restart and rotation.

### Batch 2: links and backlinks

- &#91;\[links\]\], suggestions, create from a link, rename without breaking links.
- Backlinks and unlinked mentions panel, tags.
- **Check:** renaming a note updates every link to it.

### Batch 3: handwritten notes

- Full-screen pages, templates, covers, quick note.
- Pen, highlighter, both erasers, colours, widths, undo.
- Stroke smoothing, palm rejection, finger scrolls and zooms.
- **Check:** ten minutes of real lecture writing without lag or lost strokes.

### Batch 4: PDF reading and marking

- Import, thumbnails, contents, search, page layouts and dark colours.
- Snapping highlights and underlines, handwriting over pages, export.
- **Check:** a large textbook PDF opens and scrolls smoothly.

### Batch 5: sticky notes and editing tools

- Sticky notes with typed or handwritten content, linkable from Markdown.
- Lasso move, resize and recolour; shape and line snapping; text boxes and images.
- **Check:** a link jumps to the exact sticky note.

### Batch 6: media integration

- Split view with a draggable divider: note on one side, video or music on the other.
- One-tap timestamp link; tapping it seeks the player.
- Save a video frame into a note and draw on it.
- **Check:** playback continues while you write, switch notes or rotate.

### Batch 7: revision

- Masking tape over diagrams and text, tap to reveal.
- Flashcards from highlights, sticky notes or selected text.
- Daily review queue with spaced repetition.
- One digest of all highlights and sticky notes per subject, linked to source.
- **Check:** a card opens the page it came from.

### Batch 8: polish

- Handwriting-to-text and handwriting search.
- Performance, tablet layout and backup checks.

## Later, not planned

Cloud sync, lecture audio recording with replay, pen gesture mode, graph view, dictionary lookup, laser pointer.

## Decisions for you

1. Should notes live in a visible folder on the tablet (recommended) or inside the app?
2. Is batch order right, or should media split view come before PDFs?
3. Is smoothing enough for beautification, with handwriting-to-text in Batch 8?

## Update rule

After every batch build, before the batch counts as delivered:

1. Update this plan: batch status, and any change to features, scope or decisions.
2. Add a new handoff entry under **Handoffs**, newest first. Keep the older entries.

Handoff entry format:

- **Batch and date**
- **Built:** what is in the update.zip
- **Files changed:** added, edited, removed
- **Tested:** Build Check result and tablet check, or "not yet tested"
- **Open issues:** bugs, shortcuts, anything left out
- **Next:** the next batch and what it needs from Smit

## Batch status

| Batch | Status |
| --- | --- |
| 0: groundwork and risk test | Compiles (Build Check #4), awaiting tablet test |
| 1: library and Markdown | Core compiles; part of 1b built including live preview; awaiting Build Check and tablet test |
| 2: links and backlinks | Compiles (Build Check #11), awaiting tablet test |
| 3: handwritten notes | Compiles (Build Check #6), awaiting tablet test |
| 4: PDF reading and marking | Core built, awaiting Build Check and tablet test |
| 5: sticky notes and editing tools | Compiles (Build Check #11), awaiting tablet test |
| 6: media integration | Compiles (Build Check #11), awaiting tablet test |
| 7: revision | Compiles (Build Check #11), awaiting tablet test |
| 8: polish | Not started |

## Redesign plan · approved 27 December 2026

Workflow: open Notes from the app rail, land on the library, tap + to create, study with tabs and video, mark for Review, tidy into folders, delete to Trash.

| Step | What it covers | Status |
| --- | --- | --- |
| 1: scrolling | Momentum, background page drawing, draggable scroll bar | Compiles (Build Check #11), awaiting tablet test |
| 2: library | Collapsible sidebar, thumbnails, All / PDFs / Notes, nested folders, Favourites, Recents, Trash for every type | Compiles (Build Check #11), awaiting tablet test |
| 3: new file | Canvas, Notebook, Markdown or PDF; infinite and blank by default, with options | Not started |
| 4: reader and editor | Icon toolbar, collapsible side panel, tabs, Markdown restyle | Not started |
| 5: player and notes split | The full player as one pane, notes as the other; rearrangeable | Not started |
| 6: settings | Three tabs: Library, Writing, Reading | Not started |

The PDF contents list is left out.

## Player and notes split view (step 5, tablets)

- A Notes button in the player opens a picker (new, last or library note); the existing player, with all its controls, stays as one pane while playback continues. Media in Notes opens the same layout.
- Drag the divider to resize, double-tap to swap, long-press for a menu (swap, side by side or stacked, 30/70, 50/50, 70/30). Drag a pane's handle to an edge to dock it there.
- The layout is remembered for portrait and landscape.
- **Pass when:** video plays unbroken through open, swap, rotate and close; writing works in either position; a timestamp link seeks the player.
- **Risk:** the note and handwriting screens must be made embeddable, and player gestures must stay inside its pane.

## Handoffs

### Phone usability fix · 27 December 2026

- **Built:** phone library uses a bottom bar; filters no longer scroll off; card corners, folder rows, list thumbnails, outline star and app-style dialogs; handwriting and PDF screen has a top bar, a menu and bottom tools. Phones show pen, highlighter, text highlight and eraser only, as planned.
- **Files changed:** `notes/Library.kt`, `notes/NotesFrame.kt`, `notes/HandActivity.kt`, `ui/icons/Ph.kt`, this plan.
- **Tested:** not compiled or run.
- **Open issues:** Markdown toolbar and Review are unchanged.
- **Next:** Build Check, then phone and tablet screenshots.

### Redesign step 2 design fix · 27 December 2026

- **Built:** library and Markdown screen now use the app's icon rail and rounded panel; the rail replaces the library's text sidebar.
- **Files changed:** added `notes/NotesFrame.kt`; edited `notes/Library.kt`, `notes/NotesActivity.kt`, `ui/screens/HomeScreen.kt`, `ui/icons/Ph.kt`, this plan.
- **Tested:** not compiled or run.
- **Open issues:** the Markdown toolbar is still text buttons, and handwriting and review screens keep the old look (step 4).
- **Next:** Build Check, then compare Notes with Videos on the tablet.

### Plan update · 27 December 2026

- **Built:** plan only: added step 5 (player and notes split view); settings moves to step 6.
- **Files changed:** this plan.
- **Tested:** Build Check #11 passed on steps 1, 2 and Batch 7. No tablet test yet.
- **Open issues:** none new.
- **Next:** APK release and tablet check, then step 3.

### Redesign step 2 · 27 December 2026

- **Built:** library as the Notes page: collapsible sidebar (Documents, Favourites, Recents, Review, Trash), thumbnails, All / PDFs / Notes, sort, grid or list, nested folders with colours, multi-select, scroll bar. Trash restores every file type.
- **Files changed:** added `notes/Library.kt`; edited `notes/Cards.kt`, `notes/HandActivity.kt`, `notes/HandView.kt`, `notes/NotesActivity.kt`, `ui/screens/HomeScreen.kt`, this plan.
- **Tested:** not compiled or run. Step 1 and Batch 7 are applied but have no Build Check either.
- **Open issues:** no folder rename or search in the library (search stays inside a Markdown note's list). Settings joins the sidebar in step 5. Handwritten notes have no thumbnail. Archived notes show only in the Markdown screen. Folders inside folders show in the library, not as Markdown labels. The "Notes test" button is gone.
- **Next:** Build Check, then make a folder, move a PDF with highlights into it, trash it and restore it. Then step 3.

### Redesign step 1 · 27 December 2026

- **Built:** flick momentum; PDF pages drawn in the background; a scroll bar that can be dragged, with the page number.
- **Files changed:** added `notes/PageLoader.kt`, `notes/ScrollBar.kt`; edited `notes/HandView.kt`, this plan.
- **Tested:** the scroll bar arithmetic passed off-device checks. The app is not compiled.
- **Open issues:** a page shows white for a moment on a fast jump. Zooming far in still scales a fixed-size picture. Dark pages may still cost some smoothness. Scroll bars for library lists come with step 2.
- **Next:** Build Check, then flick and drag through a large textbook. Then step 2.

### Batch 7 · 27 December 2026

- **Built:** masking tape (drag to place, tap to lift); flashcards from highlights, sticky notes or selected Markdown text; daily review with Again, Good, Easy; digest by folder, linked to the page; cards included in backup.
- **Files changed:** added `notes/Schedule.kt`, `notes/Cards.kt`, `notes/ReviewActivity.kt`; edited `notes/MediaPanel.kt`, `notes/HandView.kt`, `notes/HandActivity.kt`, `notes/NotesActivity.kt`, `notes/NoteStore.kt`, `ui/screens/HomeScreen.kt`, `AndroidManifest.xml`, this plan.
- **Tested:** the review intervals passed off-device checks. The app is not compiled.
- **Open issues:** highlights made before this batch have no saved text, so they are not in the digest; highlight them again. Cards are text only. Tape is left out of exported PDFs.
- **Next:** Build Check, then the Batch 7 check: a card opens the page it came from. Then Batch 8: polish.

### Build fix · 27 December 2026

- **Built:** restored three functions in `HandView.kt` that a Batch 5 edit had deleted.
- **Files changed:** `notes/HandView.kt`, this plan.
- **Tested:** Build Check on commit 2ee45ae failed with six errors, all from that deletion. The fix is not compiled; Batch 6 and typed timestamps have had no Build Check.
- **Open issues:** none new.
- **Next:** Build Check.

### Batch 6 (typed timestamps) · 27 December 2026

- **Built:** type a time such as 4:05 or 1:02:30 and link it to the video or song in split view: in Markdown notes, sticky notes and text boxes.
- **Files changed:** `notes/Marks.kt`, `notes/MediaPanel.kt`, `notes/NotesActivity.kt`, `notes/HandActivity.kt`, `notes/HandView.kt`, this plan.
- **Tested:** time reading and link labels passed off-device checks. The app is not compiled.
- **Open issues:** hand-drawn times are not recognised; type them in a text box or sticky note. The media panel must be open to link. A sticky note or text box links the first time only.
- **Next:** Build Check, then link a typed time in both kinds of note and tap Play.

### Batch 6 · 27 December 2026

- **Built:** media panel beside Markdown and handwritten notes (tablets), draggable divider, timestamp links that seek the player, save a video frame onto a handwritten page.
- **Files changed:** added `notes/MediaPanel.kt`; edited `notes/NotesActivity.kt`, `notes/HandActivity.kt`, `notes/HandView.kt`, `notes/Marks.kt`, this plan.
- **Tested:** link hiding in `Marks.kt` passed an off-device check. The app is not compiled.
- **Open issues:** frames can be saved only into handwritten notes and PDFs. In handwritten notes a timestamp is a sticky note. Video pauses when you leave the notes screen. Changing media from the panel is not reflected in the main player's title and queue.
- **Next:** Build Check, then the Batch 6 check (playback continues while you write, switch notes or rotate), and check the main player's video still shows after using the panel. Then Batch 7: revision.

### Batch 5 (rest) · 27 December 2026

- **Built:** handwriting inside sticky notes; text boxes; images; hold to snap rectangles and ellipses.
- **Files changed:** `notes/Shapes.kt`, `notes/HandView.kt`, `notes/HandActivity.kt`, this plan.
- **Tested:** `Shapes.kt` passed off-device checks (inside, line, rectangle, ellipse, zigzag). The app is not compiled.
- **Open issues:** rectangles snap upright only. Sticky handwriting has no pressure or colours. Images make the note file and backup larger, turn negative with dark pages, and can't be cropped or rotated.
- **Next:** Build Check and the Batch 5 check (a link jumps to the exact sticky note), then Batch 6: media.

### Batch 5 (core) · 27 December 2026

- **Built:** typed sticky notes on handwritten and PDF pages (show or hide text, copy link, open from a Markdown note); lasso move, resize, recolour and delete; hold still at the end of a stroke to straighten a line.
- **Files changed:** added `notes/Shapes.kt`; edited `notes/HandView.kt`, `notes/HandActivity.kt`, `notes/NotesActivity.kt`, `notes/NoteStore.kt`, this plan.
- **Tested:** `Shapes.kt` passed a few off-device checks. The app is not compiled. No Build Check result reported for Batch 4.
- **Open issues:** left in Batch 5: handwritten sticky content, text boxes, images, shapes other than straight lines. Lasso needs the stylus. Recolour does not change text highlights. A sticky link must be opened with the button shown when the cursor is in it.
- **Next:** Build Check, then on the tablet: add a sticky note, paste its link into a note and open it; lasso and move some writing; hold to straighten a line.

### Batch 4 (pages and search) · 27 December 2026

- **Built:** page thumbnails; whole-PDF search with matches shaded (Android 15+).
- **Files changed:** added `notes/PdfPanels.kt`; edited `notes/HandView.kt`, `notes/HandActivity.kt`, this plan.
- **Tested:** not compiled. The view options update is applied but has no Build Check yet.
- **Open issues:** contents list is left out (Android's built-in PDF reader gives none here). No underline or flick momentum.
- **Next:** Build Check, then test Batch 4 with a large textbook.

### Batch 4 (view options) · 27 December 2026

- **Built:** PDF views: single page, continuous scroll, two pages, booklet (cover alone), side scroll; dark pages. The choice is remembered.
- **Files changed:** `notes/HandView.kt`, `notes/HandActivity.kt`, this plan. The update.zip also carries Batch 4 core.
- **Tested:** not compiled.
- **Open issues:** no momentum after a flick; pages render on the main thread, so fast scrolling may stutter. No thumbnails, contents, search or underline.
- **Next:** Build Check, then try each view with a large textbook.

### Batch 4 (core) · 27 December 2026

- **Built:** an Infinite toggle for handwritten notes (pan anywhere, zoom 0.25x to 4x); import a PDF, pages with go-to-page, pen, highlighter, eraser, undo, zoom, text-snapping highlight with finger or stylus (Android 15+), export of a marked copy.
- **Files changed:** `notes/HandView.kt`, `notes/HandActivity.kt`, `notes/NoteStore.kt`, `ui/screens/HomeScreen.kt`, this plan.
- **Change from plan:** uses Android's PdfRenderer, not Jetpack PDF.
- **Tested:** not compiled. Build Check #6 passed on the previous update.
- **Open issues:** no thumbnails, contents, search, underline or dark pages. Exported pages are pictures, so their text can't be selected and files are larger. Backup keeps marks but not the PDFs. Pages render on the main thread. Turning Infinite off hides, but keeps, anything outside the page.
- **Next:** Build Check, then open a large textbook PDF and check scrolling, highlighting and export.

### Batch 3 (rename, delete, zoom) · 27 December 2026

- **Built:** rename and delete for handwritten notes, two-finger zoom up to 4x.
- **Files changed:** `notes/HandView.kt`, `notes/HandActivity.kt`, this plan. The update.zip also carries Batch 3 core.
- **Tested:** not compiled.
- **Open issues:** delete is permanent. No covers, quick note, partial eraser or extra smoothing.
- **Next:** Build Check, then the Batch 3 check: ten minutes of real lecture writing.

### Batch 3 (core) · 27 December 2026

- **Built:** handwritten notes with pages, four paper styles, pen, highlighter, stroke eraser, colours, widths, undo, finger scroll, autosave, backup.
- **Files changed:** added `notes/HandView.kt`, `notes/HandActivity.kt`; edited `notes/NoteStore.kt`, `ui/screens/HomeScreen.kt`, `AndroidManifest.xml`, this plan.
- **Tested:** not compiled. Stylus test in Notes test passed on the tablet.
- **Open issues:** no rename, delete, covers, quick note, partial eraser, zoom or extra smoothing yet. Undo history ends when the note is closed.
- **Next:** Build Check, then ten minutes of real lecture writing; reopen and check nothing is lost.

### Batch 0 change: finger highlighting · 27 December 2026

- **Built:** highlight works with a finger or the stylus; the pen stays stylus only.
- **Files changed:** `notes/InkPage.kt`, `notes/NotesTestActivity.kt`, this plan.
- **Tested:** not compiled.
- **Open issues:** a resting palm may make a stray finger highlight; Undo removes it. Writing speed and palm marks with the pen not yet reported.
- **Next:** Build Check and tablet test.

### Polish: Notes page · 27 December 2026

- **Built:** pinned and recent notes on the Notes page, gap between cards, module subtitle fixed.
- **Files changed:** `ui/screens/HomeScreen.kt`, `notes/NotesActivity.kt`, this plan.
- **Tested:** previous update runs on the tablet (Smit's screenshot). This one is not compiled.
- **Open issues:** stylus and highlight test not reported; Batch 3 waits on it. Rest of 1b pending.
- **Next:** Build Check, tablet check, Notes test result.

### README and About · 27 December 2026

- **Built:** README covers current features and permissions; About has "What's inside" and "Privacy".
- **Files changed:** `README.md`, `ui/screens/SettingsScreen.kt`.
- **Tested:** not compiled when delivered. Entry added later.
- **Open issues:** none noted.
- **Next:** Build Check.

### Batch 1b (recents, callouts) · 27 December 2026

- **Built:** Recent filter (last 20 opened), callouts with toolbar button, release version read from the manual run's tag.
- **Files changed:** `notes/NotesActivity.kt`, `notes/NoteStore.kt`, `notes/Marks.kt`, `app/build.gradle.kts`, this plan.
- **Tested:** `Marks.kt` randomised test off-device; app not compiled.
- **Open issues:** left in 1b: icon rail, folder tree, tables, images. Callouts share one colour, shaded behind the text only.
- **Next:** Build Check, APK release, manual tablet check of Batches 0 to 2.

### Batch 1b (live preview) · 27 December 2026

- **Built:** live preview hides heading, bold, italic and [[link]] marks except on the cursor's line.
- **Files changed:** added `notes/Marks.kt`; edited `notes/NotesActivity.kt`, this plan.
- **Tested:** the mark-hiding logic in `Marks.kt` passed a randomised test off-device. The app is not compiled; Build Check #5 predates Batch 2.
- **Open issues:** quote, list and checkbox marks stay visible. Still left in 1b: icon rail, folder tree, recents, tables, callouts, images. Earlier tablet tests not reported.
- **Next:** Build Check (covers Batch 2 too), then tablet test: tap, select and type around hidden marks.

### Batch 2 · 27 December 2026

- **Built:** [[links]] with suggestions, open or create from a link, backlinks and unlinked mentions, links updated on rename, tag filters.
- **Files changed:** `notes/NotesActivity.kt`, `notes/NoteStore.kt`, this plan.
- **Tested:** Build Check #5 passed on the previous update. This one is not yet compiled.
- **Open issues:** links are found by title, so duplicate titles open the newest note and their links are not rewritten on rename. Links are not clickable inside the text; put the cursor in one and tap Open. Rest of Batch 1b and tablet tests for Batches 0 and 1 still pending.
- **Next:** Build Check and tablet test. Batch 3 (handwriting) depends on the Batch 0 pen result.

### Batch 1b (part) · 27 December 2026

- **Built:** formatting toolbar (bold, italic, heading, list, checkbox, quote), pinned notes, grid or list view, up to 6 tabs on tablets. A renamed note keeps its tab and pin.
- **Files changed:** `notes/NotesActivity.kt`, `notes/NoteStore.kt`, `Backup.kt`, this plan.
- **Tested:** Build Check #4 passed on Batches 0 and 1. This update is not yet compiled.
- **Still left in 1b:** icon rail, folder tree, recents, live preview that hides Markdown marks, tables, callouts, images, tags.
- **Open issues:** tablet tests for Batches 0 and 1 not reported.
- **Next:** Build Check and tablet test, then the rest of 1b or Batch 2.

### Batch 1 (core) · 27 December 2026

- **Built:** Notes screen with cards, search, labels (folders), archive, trash, autosave, checklists, heading and bold styling. Phone shows one pane, tablet two. Backup and restore include notes.
- **Storage:** Documents/Lumen Notes with all-files access, otherwise inside the app.
- **Files changed:** added `notes/NoteStore.kt`, `notes/NotesActivity.kt`; edited `Backup.kt`, `HomeScreen.kt`, `AndroidManifest.xml`. The update.zip also carries Batch 0.
- **Not yet built (Batch 1b):** icon rail, folder tree, tabs, recents, favourites, list view toggle, live preview that hides Markdown marks, tables, callouts, images, tags, full formatting toolbar.
- **Tested:** not compiled or run.
- **Open issues:** Batch 0 tablet test still pending. Notes load on the main thread, so a very large library may be slow. Restore keeps both copies when a note differs.
- **Next:** Build Check, check notes survive restart and rotation, then Batch 1b.

### Batch 0 · 27 December 2026

- **Built:** "Notes test" screen under Notes: open a PDF, page through it, stylus pen (Jetpack Ink 1.0.0), snapping highlighter, undo. Fingers and palm are ignored. Marks are not saved.
- **Files changed:** added `notes/InkPage.kt`, `notes/NotesTestActivity.kt`; edited `HomeScreen.kt`, `AndroidManifest.xml`, `build.gradle.kts`, `libs.versions.toml`.
- **Change from plan:** highlighting uses Android's built-in PDF text selection (Android 15+), not Jetpack PDF. Choose the library for Batch 4 after this test; older Android support depends on it.
- **Tested:** not compiled or run. Past Build Checks #1–#3 passed; run it again on this update.
- **Open issues:** pages render on the main thread, so large pages may pause on turning. No zoom. The three "Decisions for you" are still open.
- **Next:** pass the tablet test, then approve Batch 1 and answer where notes are stored.

### Planning · 27 December 2026

- **Built:** nothing yet; this is the plan only.
- **Files changed:** none in the app.
- **Tested:** not applicable.
- **Open issues:** the three questions under "Decisions for you". PDF text-snapping highlights are unproven on the OnePlus Pad 2. PDF notes would be hidden on Android 8.
- **Next:** approve Batch 0.
