# Creative well if you can

NeoForge 1.21.1 · MIT · mod id `creativewell` · v0.1.3

## English

Rewrites the creative-mode inventory screen for speed and comfort.

- **Dynamic grid sizing** — the item grid resizes to fit the window instead of being fixed.
- **Scrollable tab list** on the left, so mod/pack tabs never run off screen.
- **Always-available search bar** with an optional per-tab or shared search text mode.
- **Settings** — set the column count (including unlimited), and optionally "Cram JEI too!" so JEI follows the same density.
- **Shift+click** behaviour — choose between "full stack to cursor" and "64 into backpack".
- **JEI search link** — off, one-way (JEI → here) or both ways.
- **Style** — switch between the dark modern look and a vanilla-like light grey one in the settings panel.
- **Relics** button.
- **Favorites sidebar** on the right — common items page (recently taken, live JEI bookmarks, unlimited personal favorites), quick take-out, right-click a left tab to favorite it, press `D` to remove a favorite.
- **Layout options** — hide the crafting grid, paper doll, or inventory (hotbar stays), with JEI expanding into the freed space.
- **Smooth animations** — scrolling, page turns, and tab switches (old page shrinks and fades, new page slides in from the side the tab sits on).

## 中文

重写创造模式物品栏界面，追求速度与顺手。

- 动态网格：物品网格随窗口自动伸缩，而非固定尺寸。
- 左侧可滚动标签列表，模组 / 整合包标签页不再溢出屏幕。
- 常驻搜索栏，搜索文本可选「按标签页」或「全局共享」。
- 设置项：列数设置（含无限列），并可勾选「连 JEI 一起塞满！」让 JEI 跟随相同密度。
- Shift+点击行为：可选「整叠移到光标」或「64 个进背包」。
- JEI 搜索联动：关闭 / 单向（JEI → 此处）/ 双向。
- 风格：在设置面板里切换深色现代外观与类原版的浅灰外观。
- **Relics** 按钮。
- 右侧收藏标签栏：常用物品页（最近取用、JEI 书签实时同步、无限格我的收藏），可快捷取出、右键左侧标签收藏、按 `D` 删除收藏。
- 布局选项：可隐藏合成栏、纸娃娃、物品栏（保留快捷栏），JEI 自动占用腾出的空间。
- 平滑动画：上下滚动、翻页与标签切换（旧页缩小淡出，新页按标签所在方向滑入）。

## Dependencies / 依赖

- Required / 必需：NeoForge 21.1.x on Minecraft 1.21.1
- Optional / 可选：`jei`（`>= 19.54.0.429`）、`curios`

## Build / 构建

```sh
# Windows
$env:JAVA_HOME='<path-to-jdk21>'; .\gradlew.bat build --console=plain -q

# Linux / macOS
JAVA_HOME=<path-to-jdk21> ./gradlew build
```

Output jar: `build/libs/creativewell-0.1.3.jar`. 产物：`build/libs/creativewell-0.1.3.jar`。

## License / 许可

MIT. See `LICENSE`.
