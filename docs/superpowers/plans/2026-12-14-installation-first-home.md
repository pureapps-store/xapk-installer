# Installation-first Home Implementation Plan

**Goal:** Match the approved installation-first Home mockup and keep the package icon family consistent.

**Architecture:** Compose Home uses the existing BrowseDirectory action for the new primary button, preserving picker navigation, permissions, confirmation and app data flows. Keep storage and recent sections below a compact themed hero and three-step guide. Shared drawables provide the format icon family across existing consumers.

**Constraints:** Preserve app identity, build configuration, APK handling and native confirmation. Do not distribute a new APK unless requested.

- [x] Add tests for launch visibility, step captions, and opening/closing existing Directory using the new button.
- [x] Add themed Home hero artwork and compact responsive guide; style both browse shortcuts consistently.
- [x] Use shared single-sheet package glyphs (APK, XAPK, APKM and other bundles), consistent outlines and theme tint.
- [x] Update existing tests for a scrollable Home, run builds/tests, check native preview and record results.
