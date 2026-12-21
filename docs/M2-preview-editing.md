# M2: 3D 预览中的选择与编辑

> 后续 M3 已用「选择/放置」模式取代 Add 按钮，并加入右键拖拽平移、直接放置/删除和常驻
> 放置方块选择；本文件保留 M2 当时的记录，当前交互见 [M3-editor-interaction.md](M3-editor-interaction.md)。

基于 [M1 的预览实现](M1-render-preview.md)。

## 本轮完成内容

### 1. 可编辑的工作副本

- `BlockPreviewScreen` 现在持有编辑器的 `working` 预设对象和回调
  `IntFunction<Screen> returnScreen`。
- 预览中的所有修改只改内存中的工作副本，不会自动写入配置文件；只有返回编辑器并点击
  **Save** 才会保存。
- 返回编辑器时会把选中的条目索引传回编辑器；编辑器打开到该条目所在页，并在行左侧显示
  黄色标记。

### 2. 透视相机射线拾取

- 新增 `PreviewCamera`，渲染器和鼠标拾取共用同一份 FOV、相机距离和透视变换公式。
- 鼠标位置先映射到预览视口的 NDC，再生成一条从相机出发的透视射线。
- 对当前可见的方块做 AABB slab 射线求交，选择最近命中的方块。
- 同时计算命中的面方向，用于“添加方块”时确定相邻的目标坐标。

### 3. 选中与编辑操作

- 单击方块选中其条目；当前方块以青色线框高亮，顶部提示显示选中坐标。
- 右侧按钮栏：**Add**、**Replace**、**Remove**、**Anchor**、**Undo**、**Redo**。
- **Replace** 和 **Add** 复用现有方块选择器：
  - 选择器新增 `PreviewTarget` 模式，选中方块后回到同一个预览界面实例；
  - 预览模式隐藏“Pick in world”，使用独立的返回/选择回调；
  - 选中块会更新最近使用方块列表。
- **Replace** 修改选中条目的方块。
- **Add** 进入添加模式，再点击一个方块表面，在该面的相邻空位创建一个新条目。
- **Anchor** 把选中条目设为 `anchorEntry`。
- **Remove** 删除选中条目，并修正 `anchorEntry` 索引。
- **Undo / Redo** 使用最多 64 个历史快照（条目、锚点、选中索引），每次编辑前保存快照。
- **Add** 模式显示一块可点击的地面网格；没有命中方块时，点击空网格格子会在该 Y 层创建条目。

### 4. 选择与编辑器同步

- 预览记录选中对应的条目索引；坐标到条目索引的映射来自当前可见方块。
- 编辑器新增 `highlightedEntry` 构造参数：首次打开时定位到该条目所在页，并在该行左侧绘制
  黄色标记。
- 由于编辑器不在预览打开期间显示，同步方式是“预览选择 → 返回时定位/标记”，不是双窗口
  实时并排显示。

### 5. 界面与生命周期

- 预览右侧增加编辑按钮栏，左侧保留透视视口；底部保留 **Reset view**、**Layer** 和 **Done**。
- `BlockPreviewScreen` 重写 `repositionElements()`，在窗口尺寸变化以及从方块选择器返回时
  重建按钮和布局；相机、选择、历史和添加状态保留在同一屏幕实例中。
- 点击与拖动通过移动阈值区分，拖动旋转不会误触发选中；点击时才进行射线拾取或添加。

### 6. P0 补充：空预设、地面网格与快捷键

- **地面网格**：
  - 只在 Add 模式显示；位于当前选中的 Y 层，未选层时位于结构最低层，空预设时为 Y=0。
  - 网格大小随结构 X/Z 范围增长，限制在最多 24 格半径；点击网格外或已占用的格子会被忽略。
  - 射线与 `y = groundY` 平面求交后按 `floor` 取格子，目标条目坐标为 `(cellX, groundY, cellZ)`。
  - 空预设现在可以直接在预览里点击地面创建第一个条目，不再必须先回编辑器添加。
  - 渲染使用 `RenderTypes.lines()` 自定义几何，颜色和线宽与透视视图一致。
- **键盘快捷键**：
  - `Delete` / `Backspace`：删除选中条目；
  - `Ctrl+Z`：撤销，`Ctrl+Y` 或 `Ctrl+Shift+Z`：重做；
  - `Esc` 仍由 `Screen` 处理，返回编辑器。
- **选择器取消**：在 Replace / Add 的选择器中取消，会返回同一个预览实例，不修改条目、选择或相机。

## 验证

`./gradlew runClientGameTest` 通过，M2 新增覆盖：

- 单击视口中心选中单一方块（通过反射读取 `selectedEntryIndex`）；
- 点击 **Replace** 打开选择器、搜索并选择金块，验证条目 block 改变；
- Replace 的选择器取消后，条目和选择保持不变；
- 点击 **Add** 后在方块表面点击，选择钻石块，验证新增条目相邻且被选中；
- 点击 **Anchor** 后 `anchorEntry` 正确更新；
- 点击 **Remove** 后条目数减少、锚点索引回退、选择清空；
- **Undo** 恢复删除前状态和选择，**Redo** 恢复删除后状态；
- Replace 和 Add 的 **Undo / Redo** 均能恢复对应状态；
- 预览 Done 后将选中索引回调给测试。
- 空预设点击地面网格添加第一个方块，并用 `Delete`、`Backspace`、`Ctrl+Z`、`Ctrl+Y` 验证快捷键；
- 选择器打开时调整窗口大小，取消后预览能重新布局；
- 预览编辑期间触发资源重载，预览界面和条目保持不变；
- 切换到不包含选中条目的 Y 层会清空选择；
- 编辑器打开到选中条目所在页并显示黄色行标记。

相关截图（`build/run/clientGameTest/screenshots/`）：

- `0025_snowberry_model_preview_edit.png`（初始编辑界面）
- `0026_snowberry_model_preview_edit_selected.png`（选中方块，青色线框）
- `0027_snowberry_model_preview_edit_replaced.png`（替换为金块）
- `0028_snowberry_model_preview_edit_added.png`（在相邻面添加钻石块）
- `0029_snowberry_model_preview_edit_removed.png`（删除后，Undo 可用）
- `0030_snowberry_model_preview_empty.png`（空预设初始预览）
- `0031_snowberry_model_preview_ground_grid.png`（Add 模式下的地面网格）
- `0032_snowberry_model_preview_after_picker_resize.png`（选择器打开期间调整窗口并取消返回）
- `0033_snowberry_model_preview_ground_added.png`（点击地面添加第一个方块）
- `0034_snowberry_model_preview_layer_clear.png`（切换层后清除选中与选中层显示）
- `0035_snowberry_preset_editor_selection_sync.png`（返回编辑器后定位到选中条目所在页并标记）

## 当前限制

- 每个坐标只在预览中显示一个方块；同一坐标有多个条目时，3D 视图编辑最后一条可见条目。
- 方块使用 `defaultBlockState()`，不表达连接、朝向、waterlogged 等状态。
- 地面放置只在当前层/最低层的地面网格上工作，不支持任意高度自由放置；点击网格外或已占用格子无效。
- 预览不会自动保存；离开预览后历史记录丢失，编辑器仍可整体 Cancel 丢弃工作副本。
- 特殊方块实体模型尚未系统验证；超大预设仍是逐方块提交，需要后续性能优化。
- 编辑器同步目前是返回后的页面定位和行标记，不是预览与编辑器的并排实时编辑。

## 下一步

1. 预览/编辑器的悬停提示（方块名称、坐标、条目索引）。
2. 任意高度空白放置、复制/粘贴和批量操作。
3. 特殊模型支持与大预设的渲染/内存优化。
4. 可选的双栏编辑界面或 2D 层编辑器，复用同一套选中和编辑数据结构。
