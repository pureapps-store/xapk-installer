# Merged Library implementation

Goal: Implement the approved Library mockup, preserve both existing library data destinations, and keep file-format lettering safely inset.

- [x] Write regression checking Home has exactly three navigation tabs and Library has two sub-tabs, including switching while APK permissions are pending.
- [x] Keep the existing APKs and installed Apps destinations and separate state; render one Library outer item and two equal inner tabs. Existing Home shortcuts retain their direct destinations.
- [x] Use the same library-books drawable in the header and outer navigation; decrease lettering in all canonical package glyphs without changing document outlines.
- [x] Update navigation/layout tests for the new hierarchy; verify the app and export the tested debug APK with unchanged identity.
