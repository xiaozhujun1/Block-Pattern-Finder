# M1: 3D 预览交互与生命周期

> 后续 M2 已把该预览升级为可编辑，并把选中的条目同步回编辑器；本文件保留 M1 当时的记录，
> 编辑功能见 [M2-preview-editing.md](M2-preview-editing.md)。

基于 [M0 的 PiP 渲染路线](M0-render-preview.md)。

## 本轮完成内容

### 1. 正式入口与布局

- 编辑器左上角提供 **3D Preview / 3D 预览** 按钮，预览当前 `working` 预设，不需要先保存。
- 预览界面顶部显示方块数量、整体尺寸和配置的锚点坐标。
- 底部有 **Reset view**、**Layer** 和 **Done** 三个按钮。
- `Done` / `Esc` 返回编辑器，并保留编辑器当前的工作副本和页码。

### 2. Y 层切片

- `Layer` 按钮按 `All → 每个存在的 Y 层（升序）→ All` 循环。
- 选中单层时只渲染该层的方块，但相机中心仍按完整结构确定，避免视角跳动。
- 测试预设包含 Y=0 和 Y=1 两层，截图分别验证了两层内容。

### 3. 锚点标记（移除了包围盒线框）

- 原包围盒线框位置不正确，且对预览帮助有限，已按反馈移除。
- 配置的锚点条目使用白色线框标记。
- 单层模式下，如果锚点不在当前层，则不绘制锚点线框。
- 使用 `RenderTypes.linesDepthBias()` 提交形状描边，避免线框被方块表面遮挡。
- 修正了锚点线框的坐标空间：父 `PoseStack` 已经平移过 `-center`，锚点标记只需要平移其原始方块坐标。

### 4. 透视投影与相机

- 预览从正交投影改为默认的透视投影，FOV 为 35°，使深度方向的边按透视规则汇聚。
- 相机距离按包围球和 FOV 计算，在 zoom=1 时完整结构约占视口高度的 90%；
  竖向高窄面板会额外按宽高比收紧。
- 相机空间使用标准右手视图变换和平移修正：抵消 PiP 基类为 UI 像素空间创建的中心偏移，
  并补偿基类的 Z 缩放，避免正交时代留下的左右镜像和旋转等价问题。
- 缩放通过改变相机到结构的距离实现，窗口尺寸变化时会重新计算投影参数。

### 5. 模型缓存与重载

- `BlockPreviewRenderer` 以 `BlockState` 为键缓存 `BlockModelRenderState`，缓存收集好的模型部件、染色层和特殊模型信息。
- 缓存状态在创建后只读，渲染时只调用 `submit`。
- 通过 Fabric `ResourceLoader` 注册客户端资源重载监听器，重载时调用
  `BlockPreviewRenderer.clearModelCache()`，避免继续使用旧的烘焙模型。

### 6. 生命周期与交互

- `BlockPreviewScreen.resize(...)` 会重建控件和视口布局，PiP 基类会按新尺寸重建离屏纹理。
- 修复左右拖动方向：现在向右拖动会增大 yaw，模型旋转方向与拖动方向一致。
- 修复测试输入中鼠标左键编号（26.4 输入系统左键为 1，不是 0）。

## 验证

`./gradlew runClientGameTest` 通过，覆盖：

- 编辑器 `3D Preview` 按钮打开预览、`Done` 返回编辑器；
- 预设内容（三个金块）的透视渲染与锚点线框；
- 层切片按钮循环及 Y=0 / Y=1 截图；
- 鼠标拖动后 yaw 增大（方向修复断言）；
- 滚轮缩放；
- 窗口从 854×480 调整到 960×540 并恢复；
- 关闭后重新打开预览；
- 触发客户端资源重载并确认加载界面关闭后预览可正常重新打开。

相关截图（`build/run/clientGameTest/screenshots/`）：

- `0017_snowberry_preset_model_preview.png`
- `0018_snowberry_model_preview.png`
- `0019_snowberry_model_preview_layer0.png`
- `0020_snowberry_model_preview_layer1.png`
- `0021_snowberry_model_preview_rotated.png`
- `0022_snowberry_model_preview_resized.png`
- `0023_snowberry_model_preview_after_reload.png`
- `0024_snowberry_model_preview_single_block.png`

## 已知限制

- 预览仍是只读，尚不支持在 3D 视口中点击选中、删除、替换或添加方块。
- 每个坐标只显示一个方块，使用 `defaultBlockState()`，不表达连接、朝向、waterlogged 等状态。
- 锚点线框显示的是配置的锚点条目；实际扫描时选择的最稀有锚点可能不同。
- 当前缓存只节省模型部件收集，仍按方块逐个提交；超大预设需要预览条目上限或实例化优化。
- 放大倍率较高时结构会超出视口，可用滚轮缩小或 **Reset view**。
- 特殊方块实体模型尚未系统验证。

## M2 计划

1. 在预览中做射线拾取，把鼠标位置转换为方块坐标。
2. 点击方块选中对应条目，并和编辑器条目列表同步。
3. 提供替换/删除/添加方块及选择锚点的 3D 编辑操作。
4. 预览随编辑实时更新，并加入撤销/重做。
5. 继续处理特殊模型和大预设性能。
