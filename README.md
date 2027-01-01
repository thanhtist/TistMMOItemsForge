# TistMMOItemsForge

Production-ready Minecraft plugin providing **Equipment Upgrade**, **Gem Socketing**, and **Gem Insertion** GUIs integrated natively with **MMOItems**, **MythicLib**, **Vault**, and **PlaceholderAPI**.

## Environment
- **Server:** Leaf 26.3 / Paper 26.3+
- **Java:** 25
- **Required Dependencies:** MMOItems 6.10.1+, MythicLib 1.7.1+
- **Economy:** Vault + Vault-compatible Economy Provider (e.g., EssentialsX)
- **Optional:** PlaceholderAPI

## Commands & Permissions

| Command | Permission | Description |
| :--- | :--- | :--- |
| `/tistforge upgrade` | `tistmmoitemsforge.use` + `tistmmoitemsforge.upgrade` | Open the Equipment Upgrade GUI |
| `/tistforge socket` | `tistmmoitemsforge.use` + `tistmmoitemsforge.socket` | Open the Gem Socketing GUI |
| `/tistforge gemstone` | `tistmmoitemsforge.use` + `tistmmoitemsforge.gemstone` | Open the Gem Insertion GUI |
| `/tistforge reload` | `tistmmoitemsforge.reload` (or `tistmmoitemsforge.admin`) | Reload all YAML configs safely |

## Configuration Layout
```text
plugins/TistMMOItemsForge/
├── config.yml
├── messages.yml
├── upgrades.yml
├── socket.yml
├── gemstone.yml
└── menus/
    ├── upgrade.yml
    ├── socket.yml
    └── gemstone.yml
```

## Build & Release
Automated via GitHub Actions (`.github/workflows/build.yml`): compiles on Java 25, runs unit tests, validates the produced JAR, uploads build artifacts, and publishes immutable versioned GitHub Releases.
