# PureApps Installer contributors

- Follow the ordered milestones and product boundaries in `docs/BUILD_SPEC.md`. Record commands, results and remaining verification in `docs/IMPLEMENTATION_STATUS.md`.
- Use native Android confirmation for each user-initiated install. Reuse Ackpine's normal system sessions and keep installation and expansion data outcomes distinct.
- Process only explicitly selected package files. Keep staging private and bounded, preserve the original file and keep the app offline. Use synthetic QA fixtures.
- Test security controls and the actual Android installation path, record the merged manifest and make claims only for behavior observed.
- Preserve upstream notices and history. Keep production signing information outside the repository. Release signing, distribution and Play submission require owner approval.
