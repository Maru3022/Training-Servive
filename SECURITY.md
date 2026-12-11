# Security notes

## Historical CI-only placeholder detected by Gitleaks

Gitleaks reports one historical `generic-api-key` finding in
`.github/workflows/main.yml`, commit
`fa8f631b322b9430e99cd1b84f407e6dd24c11d6`, line 69.

The value was an explicit test placeholder for `INTERNAL_GATEWAY_SECRET` in an old CI service environment block. It was not configured from a production credential source. That inline environment entry has been removed from the current workflow; the current workflow no longer defines `INTERNAL_GATEWAY_SECRET` in that service block. The exact historical fingerprint is allowlisted only so the full-history scan does not continue to report this retired test placeholder.

`.gitleaksignore` contains this single exact historical fingerprint. Full-history and current-tree scanning remain enabled. No Gitleaks rule is disabled, and any different finding remains blocking.

The historical placeholder remains in published Git history; this exception does not remove it. Removing it requires a coordinated history rewrite across affected refs, clones, forks, and retained artifacts, followed by a fresh full-history scan.
