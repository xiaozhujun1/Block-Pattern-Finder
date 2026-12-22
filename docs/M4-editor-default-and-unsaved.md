# M4: 默认 3D 编辑器、经典编辑器入口与未保存提示

> M5 已把方块选择器改为图标网格并增加当前方块图标；本文件保留 M4 入口与未保存提示的记录，
> 图标相关内容见 [M5-block-icons-and-picker.md](M5-block-icons-and-picker.md)。
>
> 后续行为修正：3D 界面的 **Done** 现在直接校验并保存当前预设后返回列表；**Esc** 才会在
> 有未保存修改时打开以下提示。Classic Editor 的 Save / Cancel / Esc 行为保持不变。
> 默认模式与按预设保留视角的后续改动见
> [M6-default-place-and-view-state.md](M6-default-place-and-view-state.md)。

基于 [M3 的编辑器交互实现](M3-editor-interaction.md)。

## 本轮完成内容

### 1. Preset Edit / New preset 默认进入 3D

- 预设列表中的 **Edit** 和 **New preset** 现在直接打开 `BlockPreviewScreen`，不再先进入旧的
  字段/条目编辑界面。
- 新增 `PresetEditSession` 作为两个编辑视图共享的编辑会话，持有：
  - 当前预设索引（新预设为 `-1`）；
  - 可编辑的 `working` 预设；
  - 最近一次保存时的快照 `baseline`；
  - 未保存比较与统一保存/校验方法。
- 3D 界面左上角新增 **Classic Editor** 按钮，用于打开原来的字段/条目编辑界面。
- Classic Editor 的 **3D Preview** 按钮、3D 的 **Classic Editor** 按钮都只是在同一编辑会话的
  两个视图之间切换，不会触发保存提示。
- 两个视图的退出行为：
  - 3D 的 **Done**：直接校验、保存并返回预设列表；
  - 3D 的 **Esc**：有未保存修改时打开提示，没有修改时直接回到列表；
  - Classic Editor 的 **Save**：保存并返回列表；
  - Classic Editor 的 **Cancel / Esc**：有未保存修改时打开提示，没有修改时直接回到列表。

### 2. 未保存修改检测与提示

- `PresetEditSession.hasUnsavedChanges()` 逐字段比较 `working` 与 `baseline`：
  id、name、enabled、color、anchorEntry 以及所有条目的 X/Y/Z/block。
- 新增 `UnsavedChangesScreen`，提供三个选项：
  - **Save**：校验并保存当前工作副本，成功后回到预设列表；
  - **Discard**：丢弃工作副本并回到预设列表；
  - **Cancel**：返回原来的 3D 或 Classic Editor 界面。
- 按 `Esc` 关闭提示等同于 **Cancel**，不会误丢弃修改。
- 从 3D 保存失败时会打开 Classic Editor 并显示具体校验错误，方便修正。
- 原编辑器界面按 `Cancel` 或 `Esc` 时会先捕获输入字段，再检查未保存修改。
- 保存逻辑集中到 `PresetEditSession.saveChanges()`：
  - 校验 id、重复 id、空条目、anchor、颜色、方块 id、是否存在非空气方块；
  - 保存时向配置写入 `working` 的深拷贝，避免后续编辑直接改到内存中的配置对象；
  - 保存成功后更新 baseline；新预设保存后更新其配置索引；
  - 调用 `ConfigManager.save` 与 `SnowberryClient.applyConfig()`。

### 3. 地面格子覆盖层

- 放置模式下，若鼠标没有命中方块表面，则对当前地面网格做射线与平面求交，定位鼠标所在的
  地面格子。
- 使用与方块面相同的半透明覆盖层绘制该格子：
  - 绿色表示目标格子可以放置；
  - 红色表示目标格子已被占用。
- 覆盖层显示在网格上方一点，避免与地面网格线 z-fighting；目标坐标仍与右键放置使用同一套
  格子计算。
- 每帧从鼠标处理器读取当前 GUI 光标位置，因此即使没有收到新的鼠标移动事件，打开界面后
  光标已经位于视口内也能立即显示目标覆盖层。
- 方块表面的覆盖层优先于地面格子覆盖层。

### 4. 编辑会话在选取流程中的传递

- 旧编辑器的区块选择器和世界方块选择流程现在会把 `PresetEditSession` 传入
  `BlockPickerScreen`、`SnowberryClient` 和 `WorldPickManager`，返回编辑器时保留：
  - 同一个工作副本；
  - 同一个 baseline；
  - 未保存状态；
  - 新预设/已有预设的索引。
- 3D 界面内的方块选择器仍然使用 `BlockPreviewScreen` 自身的预览目标和放置方块逻辑。

## 验证

`./gradlew runClientGameTest` 通过，本轮覆盖：

- 从预设列表点击 **Edit** 直接进入 3D；
- 从 **New preset** 直接进入 3D；
- 3D 的 **Classic Editor** 按钮打开原编辑界面；
- Classic Editor 的 **3D Preview** 按钮重新进入 3D；
- 放置模式悬停方块面仍显示面覆盖层；
- 放置模式悬停空地显示地面格子覆盖层（绿色）；
- 3D 中修改后点击 Done 直接保存新预设并返回列表；
- 3D 中修改后按 Esc 弹出未保存提示；
- 提示中 Cancel 返回 3D 且修改保留；
- Classic Editor 中修改后 Cancel 弹出未保存提示；
- 提示中 Cancel 返回原编辑器且修改保留；
- 提示中 Discard 返回列表且不创建预设；
- 所有既有世界选取、区域捕获、方块选择器、3D 编辑交互和相机稳定性测试继续通过。

相关截图（`build/run/clientGameTest/screenshots/`）：

- `0003_snowberry_preset_new_3d.png`（New preset 默认进入 3D，左上角为 Classic Editor）
- `0018_snowberry_preset_edit_3d.png`（Edit 默认进入 3D）
- `0037_snowberry_model_preview_ground_overlay.png`（地面格子绿色覆盖层）
- `0043_snowberry_unsaved_prompt_3d.png`（3D 退出时的未保存提示）
- `0044_snowberry_unsaved_prompt_editor.png`（经典编辑器退出时的未保存提示）

## 当前限制

- 在 3D 和 Classic Editor 之间切换时会创建对应视图的新屏幕实例；相机视角现在会在本次
  游戏进程内按预设保留，但 3D 撤销/重做历史仍不会跨视图保留。工作副本和未保存状态会保留。
- 3D 的 Done 保存只校验工作副本中的已提交字段；在 Classic Editor 中尚未解析的数字文本需要
  回到 Classic Editor 的 Save 流程处理。
- 地面格子覆盖层只覆盖现有地面网格范围，不支持任意高度自由放置。
- 悬停文字提示（方块名称/坐标）、重复坐标编辑、特殊方块模型和大预设性能优化仍未完成。

## 下一步

1. 在两个编辑视图之间保留 3D 撤销历史。
2. 悬停方块/格子信息提示。
3. 特殊模型与大预设性能优化。
