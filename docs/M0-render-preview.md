# M0: GUI 内 3D 方块模型预览 — API 验证与最小原型

> 后续 M1 已把预览默认改为透视投影，并移除了包围盒线框；本文件保留 M0 当时的验证记录。

## 结论

已确认方案 2B 在 Minecraft 26.4 客户端可行。选定路线是 **Fabric 的 PiP（Picture-in-Picture）
渲染器注册 API + 自定义 `PictureInPictureRenderer`**，使用原版方块模型渲染真实方块，而不是
物品图标或线框近似效果。

最小原型已通过客户端 GameTest，并在预设编辑器中加入了一个临时 `3D` 入口，可用于实际试玩。

## 渲染调用链

1. 客户端初始化时注册渲染器：

   ```java
   PictureInPictureRendererRegistry.register(context -> new BlockPreviewRenderer());
   ```

2. 预览界面在 `Screen.extractRenderState` 中提交不可变渲染状态：

   ```java
   graphics.guiRenderState.addPicturesInPictureState(
       new BlockPreviewRenderState(blocks, yaw, pitch, scale, center..., panel bounds...));
   ```

3. 原版 `PictureInPictureRenderer` 基类负责：

   - 创建/销毁离屏颜色与深度纹理；
   - 在面板尺寸变化时重建纹理；
   - 清空目标、设置正交投影；
   - 调用子类 `renderToTexture` 提交模型；
   - 通过 GUI 渲染管线把离屏纹理绘制到面板。

4. `BlockPreviewRenderer.renderToTexture` 使用：

   - `Minecraft.getModelManager().getBlockModelSet().get(state)` 获取烘焙方块模型；
   - `BlockModel.update(BlockModelRenderState, ...)` 生成模型部件、染色层和特殊模型信息；
   - `BlockModelRenderState.submit(poseStack, submitNodeCollector, ...)` 提交原版方块模型；
   - `Lighting.Entry.ENTITY_IN_UI`、全亮光照和 `OverlayTexture.NO_OVERLAY`。

## 视角与变换

原版物品栏实体预览通过 `Rz(180°)` 翻转 Y/Z，再绕 X 倾斜。方块预览使用相同约定，最终顺序为：

```text
Rz(180°) * Rx(-pitch) * Ry(yaw) * T(-center)
```

需要注意 `PoseStack` 是右乘矩阵：平移 `-center` 必须放在旋转之后，否则结构会绕原始坐标原点
旋转并偏离面板中心。这一点在原型调试时已定位并修正。

## 验证结果

- `./gradlew runClientGameTest` 通过。
- 编辑器左上角的 `3D` 按钮打开预览，`Done` 返回编辑器；实际预设内容（例如三个金块组成的 L
  形）可以正确显示。
- 测试用结构包含石头、石砖、金块、钻石块、玻璃、橡木楼梯、台阶和木板，验证了：
  - 真实方块纹理；
  - 非完整方块模型（楼梯、台阶）；
  - 透明方块与深度遮挡；
  - 不同坐标组合的布局；
  - 鼠标拖动旋转和滚轮缩放。
- 截图位于 `build/run/clientGameTest/screenshots/`：
  - `0017_snowberry_preset_model_preview.png`
  - `0018_snowberry_model_preview.png`
  - `0019_snowberry_model_preview_rotated.png`

## 原型限制

- 预览为只读，暂未支持点击选中、编辑或添加方块。
- 方块使用 `defaultBlockState()`，暂不表达连接、朝向、waterlogged 等状态差异。
- 暂未系统验证所有方块实体/特殊模型（`BlockModelRenderState` 带有特殊渲染器提交通道，
  但不是所有特殊模型都能在没有世界上下文的情况下正确工作）。
- 目前按每个方块逐帧重新收集模型部件，尚未缓存；大预设需要几何缓存、预览条目限制和
  更精确的自适应缩放。
- 没有层切片、包围盒/锚点标记、近邻标签等辅助显示。
- 纹理与深度目标由 PiP 基类管理，关闭界面时由原版 GUI 管线释放；窗口缩放、资源重载和多个
  预览状态并存尚需在 M1 补充测试。

## M1 下一步

1. 设计正式预览入口和界面布局。
2. 增加 Y 层切片、包围盒、锚点标记和更精确的自适应缩放。
3. 缓存预览几何，处理大预设和特殊方块模型。
4. 补充资源生命周期测试（关闭/重开、窗口缩放、资源重载）。
5. 为 M2 的点击选中与实时编辑联动预留数据接口。
