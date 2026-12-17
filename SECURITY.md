# Security

Please report suspected vulnerabilities privately. If the repository's **Security** tab offers **Report a vulnerability**, use that form. Otherwise open an issue requesting a private contact channel without describing the vulnerability.

Include the app version or commit, Android version, impact and minimal steps using synthetic data. Never attach credentials, signing files, personal workout history or private document links.

## Data handling

The app stores workout history in its private SQLite database. Optional backups contain start times and durations in plain text. A SHA-256 checksum detects accidental corruption. Anyone with write access can change the file and recompute the checksum. Only import files from sources you trust.

Keep the signing keystore and its password outside the repository. Run `./tools/check-secrets.sh` before publishing. If a credential is exposed, revoke or rotate it promptly and contact the maintainer privately.
