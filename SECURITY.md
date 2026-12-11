# Security Policy

## Reporting a Vulnerability

If you discover a security or privacy issue (e.g., unintended card activation, sensitive AID leakage, or privilege abuse), please open a private security advisory or contact the maintainers directly rather than posting real card dumps publicly.

## Scope & Safety Boundaries

- Never commit real card AIDs, UIDs, keys, signing keystores (`*.jks`, `*.keystore`), or `.envs/` config files.
- Rotation strictly checks that the active card belongs to the user-selected `{A, B}` pair and never modifies transit or payment cards.
