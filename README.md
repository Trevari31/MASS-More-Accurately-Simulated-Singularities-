# More Accurately Simulated Singularities (M.A.S.S.)

**A visual mod for Starsector 0.98.5a-RC10** · Version 1.0.0 · By Trevari31

[**Download M.A.S.S. 1.0.0**](https://github.com/Trevari31/M.A.S.S.-More-Accurately-Simulated-Singularities-/releases/download/v1.0.0/MASS_v1.0.0.zip) · [Installation](#installation) · [Settings](#settings) · [Changelog](./CHANGELOG.txt)

I made M.A.S.S. because I wanted Starsector’s black holes to look more realistic. When I saw dust spiraling toward a black hole, I wanted to see it feed an accretion disk. For a black hole with no nearby dust, I wanted the bending of starlight to give it away.

## In-game screenshots

**Accretion disk · Gamma Mayda**  
The inner edge glows white-hot. Amber spiral arms light up the surrounding dust rings.

[![An amber accretion disk and illuminated dust rings in the Gamma Mayda system](./screenshots/accretion-disk.webp)](./screenshots/accretion-disk.webp)

**Diskless black hole · Gamma Mbombo**  
Pan the camera to see the stars and nebula bend around the black hole’s shadow.

[![Starlight and a golden nebula bending around a diskless black hole in Gamma Mbombo](./screenshots/diskless-lensing.webp)](./screenshots/diskless-lensing.webp)

[View the simulated disk preview](./preview.png)

## What determines the view?

In **Automatic** mode, M.A.S.S. looks at the dust around each black hole. Nearby bands, spirals that reach the center, and belts shared with a companion can give it an accretion disk. A distant belt alone can leave it diskless. This is a visual approximation based on the system Starsector generated.

- **Accreting black holes** have a rotating disk, a bright inner rim and a moving halo. Nearby dust and debris catch the amber light. Rotation follows local motion where the game provides it.
- **Diskless black holes** bend the background around a dark center. Surrounding objects keep Starsector's lighting.
- **Hyperspace windows** show the same disk choice as the destination. Both types use the game's purple rim and match a typical yellow-star window when one is available. Pan across a diskless window to see the lensing.
- **Intel and starfield maps** use amber spiral icons with separate size controls.

## Installation

1. Extract `MASS_v1.0.0.zip` into the Starsector `mods` folder. Check that `Starsector/mods/MASS/mod_info.json` exists.
2. Enable **More Accurately Simulated Singularities (M.A.S.S.)** in the launcher.
3. Start a new campaign or load an existing save. No additional mods are required.

You can add or disable M.A.S.S. mid-campaign. The effects are temporary and the mod clears its visual entities before saving. It leaves system generation, travel rules, orbits and combat unchanged.

## Settings

For the in-game menu, enable **LunaLib** and its dependency **LazyLib**. Open **Mod Settings**, choose **More Accurately Simulated Singularities**, then save your changes. They apply on the next campaign update, even while paused. Reopen the map to refresh its icons.

Without LunaLib, close Starsector and edit `data/config/settings.json` inside the mod folder. Leave the graphics entries intact. Each key below starts with `trevari31Mass`. For example, `trevari31MassDiskMode` is the disk selection. Saved LunaLib values take priority when available.

| Black holes | Default | Effect |
|---|---|---|
| DiskMode | 0 | Choose automatically (0), always show a disk (1) or always show a diskless hole (2). Also controls the view through jump points. |
| DiskLimit | 12 | Maximum gap to dust in black hole radii, from 1 to 36. A tagged disk or a spiral that reaches the center still qualifies. |
| DiskSpeed | 1.0 | Rotation multiplier from 0 to 3. Set to 0 to freeze rotation in both views. |
| ReverseFlow | false | Reverse the inferred direction of rotation. |
| Lensing | true | Bend the in-system background. |
| LensStrength | 2.5 | Set lensing strength from 0.5 to 5 in both views. |

| Lighting | Default | Effect |
|---|---|---|
| Bloom | true | Soften highlights around the brightest parts of the disk. |
| BloomStrength | 1.0 | Set bloom intensity from 0.1 to 2. |
| Halo | true | Show the moving light around an accreting black hole. |
| HaloStrength | 1.0 | Set halo intensity from 0.1 to 2. |
| AmberLighting | true | Light surrounding material with the disk's amber tint. |
| RingFilter | true | Refine the color of illuminated dust and debris. Turn off for a simpler tint. Requires amber lighting. |
| SoftenOverlap | false | Reduce opacity where secondary debris bands overlap. The default keeps their original opacity. |

| Hyperspace | Default | Effect |
|---|---|---|
| JumpLight | true | Enable black hole window changes. |
| PortalImages | true | Show animated interiors. Disable for a simple amber preview. Requires window changes. |
| MatchYellowStar | true | Match a typical yellow-star opening. Disable for native black hole sizing. Requires animated interiors. |
| PortalLens | true | Bend stars in a diskless window as the camera moves. Requires animated interiors. |

| Maps and logs | Default | Effect |
|---|---|---|
| MapScale | 1.0 | Scale Intel map icons from 0.5 to 1.5. |
| StarscapeScale | 1.0 | Scale starfield icons from 0.5 to 1.5. |
| IconBrightness | 1.0 | Adjust both icons from 0.35 to 1. |
| Diagnostics | false | Log disk selection and window sizing. Search `starsector-core/starsector.log` for `M.A.S.S.` |

## Compatibility and feedback

M.A.S.S. targets Starsector's standard `black_hole` type. Custom stellar bodies may keep their own appearance. Mods that replace the same icons, edit black hole visuals or apply screen effects can change the result. For unusual ring colors, try turning off **Ring color filter**.

To report a problem, include a screenshot, your game and mod versions, other graphics mods and where you saw it. For a disk selection issue, include the system name and any nearby rings or companion stars.

## Credits

Created by **Trevari31**. Starsector and the original ring and icon artwork are by **Fractal Softworks**. M.A.S.S. uses recolored artwork and the game's own jump point effects. AI tools assisted with the code and disk artwork. [Browse the Java source](./MASS/src/trevari31mass).

## Verify the download

SHA-256 for `MASS_v1.0.0.zip`

```text
aedef4452c920d569ce04db3c2a9002b31ab0f5d711c63f5000c1180723b5004
```
