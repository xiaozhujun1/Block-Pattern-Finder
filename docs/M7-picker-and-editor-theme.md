# M7: 深色卡片主题（方案 A，阶段一与阶段二）

基于 [M5 的图标网格选择器](M5-block-icons-and-picker.md)。

> 本轮同时把 3D 相机视角从配置文件改为仅保存在本次游戏进程内；详见更新后的
> [M6-default-place-and-view-state.md](M6-default-place-and-view-state.md)。

> M8 已在此主题基础上加入选择器滚动网格、3D 最近方块快捷栏，并把预设列表纳入统一主题；
> 见 [M8-scroll-recent-and-preset-theme.md](M8-scroll-recent-and-preset-theme.md)。

## 本轮范围

按方案 A「深色现代卡片」实施前两个阶段：

1. 方块选择器整体换主题，3D 侧栏当前方块按钮同步。
2. 3D 编辑器侧栏/底部按钮和 Classic Editor 按钮统一主题。

未在本轮范围内：可滚动网格、最近使用/全部标签、收藏、键盘导航，以及预设列表、结果列表、
设置界面的换肤。

## 实现内容

### 1. 主题工具

- 新增 `SnowberryTheme`：
  - 统一的主文字、次要文字、弱化文字、金色强调色与卡片背景色；
  - 不依赖额外贴图的圆角矩形/面板绘制；
  - 选中/悬停/禁用状态使用的卡片颜色；
  - 搜索框放大镜小图标与文字截断工具。
- 新增 `SnowberryButton`：
  - 替代原版按钮贴图，绘制深色圆角卡片；
  - 支持普通和金色强调两种样式；
  - 悬停提亮、禁用变暗、聚焦描边；
  - 保留按钮 message，用于无障碍播报和测试定位。

### 2. 方块选择器

- 整个界面增加深色遮罩和居中的圆角主面板。
- 搜索框：
  - 去掉原版黑色有边框 `EditBox`；
  - 使用自定义深色圆角框、搜索图标、占位文字和聚焦金色边框。
- 顶部信息：
  - 标题、页数、方块数量和当前方块信息统一使用主题文字颜色；
  - 当前方块显示为右侧的圆角卡片（图标 + 名称）。
- 方块网格：
  - 方格改为深色圆角卡片，悬停提亮；
  - 当前方块使用金色双层边框和暗金色底色；
  - 保留 32px 图标、短名称和悬停完整 ID 提示。
- 底部按钮：
  - `Prev` / `Next` / `Cancel` 使用普通深色按钮；
  - `Pick in world` 使用金色强调按钮；
  - 分页、搜索、最近使用排序、预览模式下隐藏 `Pick in world` 等行为不变。

### 3. 3D 编辑器与 Classic Editor

- 3D 编辑器：
  - 左上角 `Classic Editor` 按钮换为主题按钮；
  - 侧栏 `Mode`、`Replace`、`Remove`、`Anchor`、`Undo`、`Redo` 统一为主题按钮；
  - 当前放置方块按钮沿用图标按钮，改为深色卡片背景；
  - 底部 `Reset view`、`Layer`、`Done` 统一主题，`Done` 使用金色强调；
  - 主面板边框、标题、信息行颜色同步主题。
- Classic Editor：
  - 所有通过 `addButton` 创建的按钮统一主题；
  - `Save` 使用金色强调按钮；
  - 输入框仍保留原版样式（不在本轮范围）。
- 未保存提示：
  - `Save`、`Discard`、`Cancel` 同步主题按钮，避免从编辑器进入提示时风格割裂。

## 验证

`./gradlew runClientGameTest` 通过，覆盖：

- 选择器面板、搜索框、当前方块卡片、图标网格、分页和搜索结果；
- 当前方块金色高亮；
- 3D 编辑器默认放置模式和全部侧栏/底部按钮；
- Classic Editor 的 3D Preview、Pick、Remove、Add entry、Select region、Save、Cancel 等按钮；
- 未保存提示的三个按钮；
- 既有扫描、世界选取、区域捕获、方块图标、3D 编辑和相机保留测试继续通过。

相关截图：

- `0005_snowberry_block_picker.png`（选择器主题）
- `0038_snowberry_block_picker_current_empty.png`（当前方块高亮）
- `0003_snowberry_preset_new_3d.png`（3D 编辑器按钮主题）
- `0004_snowberry_preset_editor.png`（Classic Editor 按钮主题）
- `0043_snowberry_unsaved_prompt_3d.png`（未保存提示按钮主题）

## 当前限制

- 圆角由 GUI 填充绘制，没有使用真实模糊或半透明玻璃效果。
- 选择器仍为 5 列 × 3 行分页网格，尚未实现滚动网格、标签和收藏。
- 预设列表、结果列表、设置界面以及 Classic Editor 的输入框仍使用原版样式。
- 主题颜色目前为固定值，尚未提供主题切换或用户自定义强调色。
