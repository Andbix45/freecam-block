<div align="center">
  
<img height="90" alt="Freecam Block" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/Logo.png" />

**A lightweight, fully server-side anti freecam Minecraft plugin.**

<p align="center">
  <img width="12.2093%" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/platform-badges/Bukkit.svg" alt="Bukkit">
  <img width="12.2093%" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/platform-badges/Spigot.svg" alt="Spigot">
  <img width="11.4341%" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/platform-badges/Paper.svg" alt="Paper">
  <img width="12.5969%" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/platform-badges/Purpur.svg" alt="Purpur">
  <img width="15.6977%" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/platform-badges/Pufferfish.svg" alt="Pufferfish">
  <img width="10.2713%" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/platform-badges/Folia.svg" alt="Folia">
</p>

Freecam Block is a lightweight anti-freecam plugin that uses the sign translation vulnerability ([MC-265322](https://wurst.wiki/sign_translation_vulnerability)) to kick players using freecam mods before they join the server, allowing server owners to ban freecam.
</div>

<p align="center">
  <img width="600" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/demo.webp" alt="Freecam Block Demo">
</p>
<div align="center"><b>Supports Minecraft 1.21.5 – 26.4.1</b></div>

---

<p align="center">
  <img height="30" alt="Features Logo Image" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/headers/features.png" />
</p>

- Fully server side detection.
- Detects and kicks players immediately upon joining.
- Supports multiple freecam mods.
- No external dependencies.
- Compatible with Bukkit, Spigot, Paper, Folia and Paper forks.

---

<p align="center">
  <img height="30" alt="Supported Mods Title" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/headers/supported-mods.png" />
</p>

<table align="center">
  <tr>
    <td align="center" width="90">
      <a href="https://modrinth.com/mod/freecam">
        <img src="https://cdn.modrinth.com/data/XeEZ3fK2/9529a900a2aa6ed56c1b3167f165bac91b3acd6e.png" width="48" alt="Freecam"><br>
        <b>Freecam</b>
      </a>
    </td>
    <td align="center" width="90">
      <a href="https://modrinth.com/mod/easy-freecam">
        <img src="https://cdn.modrinth.com/data/CHn2cb7p/ae9fc3b116f448e1bf107f1bc6e6c89728cfa670.png" width="48" alt="Easy Freecam"><br>
        <b>Easy Freecam</b>
      </a>
    </td>
    <td align="center" width="90">
      <a href="https://modrinth.com/mod/freecam-by-zergatul">
        <img src="https://cdn.modrinth.com/data/n50wKSgO/725618ede5dd8001dfa67cd7d63b8dbd8523ca12.png" width="48" alt="Zergatul's Freecam"><br>
        <b>Zergatul's Freecam</b>
      </a>
    </td>
    <td align="center" width="90">
      <a href="https://modrinth.com/mod/cameratweaks">
        <img src="https://media.forgecdn.net/avatars/thumbnails/1258/755/64/64/638819747180709514.png" width="48" alt="Camera Tweaks"><br>
        <b>Camera Tweaks</b>
      </a>
    </td>
    <td align="center" width="90">
      <a href="https://modrinth.com/mod/legacyfreecam">
        <img src="https://cdn.modrinth.com/data/tWqI1yhH/4306a001dc58124dd6a7c0f4f002661e29bc2de8_96.webp" width="48" alt="Legacy Freecam"><br>
        <b>Legacy Freecam</b>
      </a>
    </td>
  </tr>
</table>

> [!NOTE]
> Freecam Block detects supported freecam mods. It is not designed to prevent every possible freecam implementation. There are mods specifically designed to bypass this method.

---

<p align="center">
  <img height="30" alt="Configuration Title Image" src="https://raw.githubusercontent.com/Andbix45/freecam-block/assets/headers/configuration.png" />
</p>

Each mod can be individually enabled or disabled in `config.yml`.

Players whose username starts with `bedrock-prefix` bypass freecam detection. Set it to `""` to disable the bypass.

The kick message supports MiniMessage formatting and the `<mod>` placeholder.
  
```yaml
# Enable or disable detection of individual freecam mods.
detection:
  freecam: true
  easy-freecam: true
  zergatul-freecam: true
  camera-tweaks: true
  legacy-freecam: true

# Bypass detection for Bedrock players whose username starts with this prefix (set to "" to disable).
bedrock-prefix: "."

# The message shown when a prohibited mod is detected.
kick-message: '<red>The <white><mod></white> mod is not permitted on this server.<newline>Please remove it and join again.</red>'
```
---

<div align="center">
  Source available · Licensed under <a href="https://github.com/Andbix45/freecam-block/blob/main/LICENSE">MRL-1.0</a><br>
  <sub>Official downloads: <a href="https://modrinth.com/plugin/freecam-block">Modrinth</a> · <a href="https://github.com/Andbix45/freecam-block/releases">GitHub</a></sub>
</div>
