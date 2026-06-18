🛠️ Actionbar / Keybind Router

![Minecraft Version](https://img.shields.io/badge/Minecraft-1.20.1-brightgreen)
![Forge Version](https://img.shields.io/badge/Forge-47.3.0+-orange)
![License](https://img.shields.io/badge/License-CC%20BY--NC%204.0-blue)
[![YouTube Showcase](https://img.shields.io/badge/YouTube-Showcase-FF0000?logo=youtube&logoColor=white)](https://youtu.be/ClCKPNa7ixE)
[![Support on Ko-fi](https://img.shields.io/badge/Ko--fi-Support_Project-F16061?logo=ko-fi&logoColor=white)](https://ko-fi.com/karlkarlmann)

A Minecraft Forge mod for version 1.20.1.

==============================

Stop the Keybind Chaos.

📖 The Origin Story
-------------------

This mod was born out of pure necessity. While developing a large RPG progression mod ("Stones"), I hit a wall: my keyboard was already completely cluttered with keybinds from dozens of other installed mods. There was literally no physical space left to comfortably bind new active skills.

Instead of giving up or forcing players into awkward key combinations, I built a keybind hijacking system. It routes multiple abilities into just three dedicated slots. What started as a desperate workaround for my own mod turned out to be an incredibly useful tool for playing heavily modded Minecraft in general. So, I decoupled it into this standalone utility.

📝 How it Works
---------------

Actionbar solves extreme keybind clutter by intercepting key state queries at the input level (via Mixins). It allows you to assign discovered mod abilities to 3 configurable Action Slots (default: `R`, `G`, `V`). The original mods remain fully functional, completely unaware that their inputs are being safely routed through a centralized UI.

✨ Key Features
--------------

-   **Slot-Based Key Routing:** Assign any registered keybind to one of the Action Slots using the in-game inventory UI.

-   **Bypass Mode (Original Key Control):** If you prefer to use a captured skill's original keybind, you can set it to "Bypass". Bypassed skills are visually docked as index tabs peeking behind your main slots in the HUD.

-   **Hide Unused Skills:** Clean up your UI by completely hiding passive or unused keybinds from the selection menu.

-   **Integrated Icon Exporter:** Click the "Export RP Template" button in the pause menu. The mod will automatically generate a ready-to-use Resource Pack template in your `.minecraft` folder, allowing you to quickly draw custom 16x16 PNG icons for any captured keybind.

-   **Cooldown & Channeling Support:** The HUD renders active cooldowns. Hold-to-cast (channeling) abilities are natively supported, accurately mirroring the physical key state to the hijacked mod.

🎮 How to Use (Inventory UI)
----------------------------

Open your inventory to manage your Actionbar slots. The slots are displayed next to your character model.

-   **Left Click (Slot):** Open the dropdown menu for a slot.

-   **Left Click (Skill):** Assign the skill to the active slot.

-   **Ctrl + Click (Skill):** Toggle **Bypass Mode**. The skill returns to its original keybind, but is docked as a tab behind the slot for visual tracking.

-   **Right Click (Skill):** **Hide** the skill from the dropdown menu.

-   **Hold Shift:** Reveal all hidden skills in the dropdown menu.

🎓 For Developers: API Integration
----------------------------------

While Actionbar automatically captures standard keybinds, other mods can hook into the system directly to provide custom icons, precise cooldowns, or complex triggers without relying on key mapping.

### Available Interfaces:

-   `net.actionbar.features.ActionSystem.ActionGatherer`: Push custom abilities into the Actionbar selection menu.

-   `net.actionbar.features.ActionSystem.ActionDataProvider`: Provide custom `ResourceLocation` icons, dynamic Tooltips, or integer-based Cooldowns (in ticks) for your specific actions.

-   `net.actionbar.features.ActionSystem.ActionTriggerHandler`: Define custom logic that executes when a player presses an Actionbar slot containing your skill ID.

**Example Registration:**

```
ActionSystem.registerDataProvider(new MyCustomSpellDataProvider());
ActionSystem.registerTriggerHandler(new MyCustomSpellCaster());

```

🛠️ Installation
----------------

1.  Ensure you have the required mod loader (Forge) installed.

2.  Drop the `.jar` file into your `mods` folder.

3.  Launch the game. Press `ESC` to find the Resource Pack Exporter if you want to create custom icons.

📜 License
----------

This project is licensed under the Creative Commons Attribution-NonCommercial (CC BY-NC) license.

-   **Attribution:** You must give appropriate credit.

-   **NonCommercial:** You may not use this material for commercial purposes.