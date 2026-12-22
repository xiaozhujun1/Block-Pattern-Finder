# M9: 3D 预设信息与面覆盖层颜色设置

基于 [M8 的滚动网格与预设列表主题](M8-scroll-recent-and-preset-theme.md)。

## 本轮完成内容

### 1. 3D 编辑器编辑预设名称

- 3D 编辑器顶部右侧新增 **Preset Info** 按钮，仅在共享编辑会话中显示。
- 点击后打开新的 `PresetInfoScreen` 对话框：
  - 名称输入框；
  - 包围盒颜色输入框和实时颜色预览；
  - `Save` / `Cancel` 按钮。
- 保存后写回共享编辑会话的工作副本：
  - 名称立即反映在 3D 编辑器顶部标题；
  - 标题过长时自动截断；
  - 名称修改仍遵循未保存提示流程，只有 **Done**、Classic Editor 的 Save 或提示中的 Save
    才会写入 `snowberry.json`。
- 对话框本身使用深色主题和自定义输入框/按钮。
- 名称为空时，3D 标题回退显示 `3D preview`；预设列表仍使用 id 作为空名称的显示回退。

### 2. 在 3D 编辑器中设置预设包围盒颜色

- 预设的 `color` 字段原本已存在于配置中，用于世界包围盒和 HUD 颜色；本轮将其编辑入口
  扩展到 3D 编辑器。
- `PresetInfoScreen` 的 `Bounding box color` 字段：
  - 支持 `#RRGGBB` 或 `#AARRGGBB`；
  - 颜色值不合法时显示 `Color must look like #RRGGBB or #AARRGGBB`，对话框不关闭；
  - 右侧显示颜色预览。
- 保存到工作副本后，最终由编辑器保存流程写入 `preset.color`，并经过现有搜索/渲染刷新流程
  应用到新包围盒和 HUD。
- Classic Editor 原有的 Color 字段仍然保留。

### 3. 设置中的 3D 面覆盖层颜色

- `Settings` 新增 `faceOverlayColor`，默认 `#55FF99`。
- `ConfigManager`：
  - 读取配置时校验颜色，无效值回退默认；
  - 新增 `isValidColor` 与 `parseFaceOverlayColor` 工具；
  - 六位 RGB 使用编辑器默认的半透明 alpha（`0x7F`）；
  - 八位 ARGB 可显式指定透明度。
- 设置页面新增 **Face overlay color** 字段和颜色预览：
  - 输入颜色并保存后写入 `settings.faceOverlayColor`；
  - 非法颜色会阻止保存并显示错误。
- `BlockPreviewRenderState` 新增面覆盖层颜色字段，`BlockPreviewRenderer` 使用该颜色绘制
  可放置的方块面/地面覆盖层。
- 被占用或不可放置的目标仍使用红色，以保留可放置/不可放置的视觉语义。

## 验证

`./gradlew runClientGameTest` 通过，本轮覆盖：

- 从 3D 编辑器打开 **Preset Info**；
- 修改预设名称和包围盒颜色，点击 Done 后新预设的 `name` 和 `color` 写入配置；
- 设置页面输入面覆盖层颜色并保存到 `settings.faceOverlayColor`；
- 六位颜色的默认半透明转换结果正确；
- 既有扫描、选择器、滚动网格、最近方块、3D 编辑、视角保留和主题界面测试继续通过。

相关截图：

- `0045_snowberry_preset_info.png`（3D 的 Preset Info 对话框）
- `0012_snowberry_settings.png`（设置页面的面覆盖层颜色字段与预览）
- `0003_snowberry_preset_new_3d.png`（3D 顶部显示预设名称和 Preset Info 按钮）

## 当前限制

- 名称和颜色仍通过十六进制文本输入，没有提供调色板或取色器。
- Preset Info 修改的是工作副本，仍需通过 Done/Save 才会写入磁盘。
- 面覆盖层颜色只控制“可放置”的颜色；被占用目标的红色保持固定。
- 设置页面本身仍使用原版控件样式，未纳入深色卡片主题。
