# M6: 默认放置模式与按预设保留视角

基于 [M4 的编辑器入口与未保存提示](M4-editor-default-and-unsaved.md)。

## 本轮完成内容

### 1. 进入 3D 编辑器默认使用放置模式

- `BlockPreviewScreen` 的初始 `mouseMode` 从 `SELECT` 改为 `PLACE`。
- 从预设列表进入 3D、从 Classic Editor 的 **3D Preview** 返回 3D，都会以放置模式打开。
- 选择、替换、移除、锚点等操作仍需先点击侧栏 **Mode** 按钮切换到选择模式。
- 左键拖动旋转、右键拖动平移、滚轮缩放不受默认模式影响。

### 2. 按预设保留视角状态

- 新增进程内存储 `PreviewViewStore`，以预设 id 为键保存该预设上次的相机状态：
  - 水平旋转 `yaw`、俯仰 `pitch`、缩放 `zoom`；
  - 平移偏移 `panX` / `panY` / `panZ`；
  - 相机取景参考 `viewCenterX/Y/Z` 与 `viewSizeX/Y/Z`。
- 视角状态只保存在本次游戏进程的内存中，不写入 `snowberry.json`；关闭游戏后清空。
- `BlockPreviewScreen` 构造时从内存读取当前预设的视角状态；进入时：
  - 恢复旋转、缩放、平移；
  - 同时恢复取景参考，因此重新打开同一预设时，即使期间增删过方块，视角也不会重新取景。
- 屏幕 `removed()` 时把当前视角状态写回内存。因此以下场景都会保留视角：
  - 点击 **Done** 或按 **Esc** 离开后重新打开同一预设；
  - 在 3D 与 Classic Editor 之间切换；
- 视角按预设分别保存：打开另一个预设时使用该预设自己的上次视角；没有记录的预设使用默认视角。
- `PresetEditSession.saveChanges()` 在预设 id 被修改时，会把旧 id 下的内存视角记录迁移到新 id。
- `PreviewViewState` 在加载时会忽略非有限的数值，并忽略无效的取景尺寸。
- **Reset view** 仍然重置相机，并重新取景当前结构；之后离开界面时会把重置后的状态写回内存。

### 3. 关于 “The Other Players screen is only available in multiplayer worlds”

- 该提示不是 Snowberry 添加的，也无法通过 Snowberry 的界面配置直接删除。
- 它来自原版 `Gui.handleKeybinds()`：在单人世界中按下原版 **Other Players**
  按键（默认 `P`）时，原版会显示
  `multiplayer.other_players.not_available` 提示。
- 当前运行目录的 `options.txt` 中：
  - `key_key.otherPlayers` 绑定为 `P`；
  - `key_key.snowberry.open_menu` 也绑定为 `P`。
  因此每次用 `P` 打开 Snowberry 菜单时，原版 Other Players 绑定也会同时触发。
- 处理方式是修改按键绑定，而不是删除提示：
  - 进入 **控制 → 杂项**，把 **Open Snowberry menu** 改到不冲突的按键（默认是 `B`）；
  - 或在 `options.txt` 中把 `key_key.snowberry.open_menu` 改回 `key.keyboard.b`。
- 该提示用于告知玩家 Other Players / 社交界面在单人世界中不可用，是原版行为；
  不建议用额外代码屏蔽原版提示。

## 验证

`./gradlew runClientGameTest` 通过，本轮覆盖：

- 新建 3D 预览时 `mouseMode` 为 `PLACE`；
- 重新打开同一预设后视角模式仍为 `PLACE`；
- 修改拖动/缩放/平移后关闭并重新打开同一预设，`yaw`、`zoom`、`pan` 恢复一致；
- 在关闭期间向预设添加方块后重新打开，取景参考仍保持一致；
- 视角状态仅通过内存存储读取，不依赖配置中的字段；
- 原有选择、替换、删除、锚点、撤销/重做、放置覆盖层和未保存提示测试继续通过。

相关截图：

- `0003_snowberry_preset_new_3d.png`（3D 界面默认显示 `Mode: Place` 和地面网格）
- `0036_snowberry_model_preview_ground_grid.png`（空预览默认即处于放置模式）

## 当前限制

- 视角状态只在本次游戏进程内有效；关闭游戏后不会保留，下次启动恢复默认视角。
- 视角记录以预设 id 为键；如果直接修改预设 id 且不经过编辑器的保存流程，旧 id 下的视角
  仍留在内存中，新 id 会使用默认视角。
- 撤销/重做历史仍不会跨 3D 与 Classic Editor 视图保留。
