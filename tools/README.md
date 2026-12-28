# Rebranding tools

`rebrand.py` turns a pristine copy of an upstream project into a differently
named one. It renames files and folders, rewrites the brand strings in every
text file (sources, plist, Makefile, Cargo manifest, desktop entry, website,
docs, workflows), and leaves binary assets alone.

## Rename the app

1. Edit `brand.json`. `app_name` is the display name, `bundle_id` the macOS
   bundle identifier, `domain` the site, `repo_url` the GitHub repository.
2. Run the script against a clean upstream checkout, telling it which identity
   to replace:

```bash
python3 tools/rebrand.py \
  --brand tools/brand.json \
  --upstream-config upstream.json \
  --src ../upstream --dst ../my-app
```

`upstream.json` holds the identity being replaced (name, domain, repository).
Keep it out of your repository. `--dst` must not exist unless you pass
`--force`, and the script never writes to `--src`, so re-running with a
different name always starts clean.

## What it does not do

- It does not redraw images. Icons, DMG backgrounds and banners carry the old
  name in their pixels and must be regenerated separately.
- It does not rewrite prose. README, LICENSE and CHANGELOG need a human pass.
- It cannot compile anything. Build on the target platform after renaming.

## Defaults in this repository

The checked-in `brand.json` is the one used to produce this project
(`Voxtype`, `dev.voxtype.app`, `voxtype.app`).
