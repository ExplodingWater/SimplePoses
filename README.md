# SimplePoses

Small Paper plugin adding `/sit` and `/crawl`. No dependencies, no config, works out of the box.

`/sit` mounts you on an invisible armor stand so you look like you're sitting. Press sneak to get up. `/crawl` forces the crawling animation by sending a fake block above your head client-side — nothing is placed in the world. Both commands are toggles and clean up properly on disconnect or reload.

## Commands

| Command | Description |
|---------|-------------|
| `/sit` | Sit down / stand up |
| `/crawl` | Toggle crawling |

## Permissions

Both `simpleposes.sit` and `simpleposes.crawl` default to true.

## Building

```bash
./gradlew jar
```

## Requirements

- Paper 26.1.2 (`26.1.2.build.72-stable`)
- Java 25+
