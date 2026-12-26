# 雾时项目验收

- 项目总览和未发布流水见 [README](README.md)。[验收台账](docs/findings.csv) 延续 1.0.7 的 A–X 记录，后续在同一表中维护复现方法、处理和验证结果。G 项暂缓。
- 编辑器离线运行。桌面输出为 MTZ 内的 `clock_2x4`，天气由桌面读取。保留主题手动导入和放置步骤。分享 ZIP 去除个人数据，私人备份仅在确认后恢复素材和作品。
- 按 [构建和验证](README.md#构建和验证) 运行检查。重点覆盖 `EditorRegressionTest`、`ArchiveTest`、`ThemeRegressionTest` 和 `tests/test_fetch.py`。模拟界面、解析导出文件与 HyperOS 真机验收分开记录。
- 真机复查时，用独立名称导出并手动添加到空位，核对跨分钟更新、日期农历、天气缺失和恢复、互斥图层左右两侧的点击目标。保留已有桌面实例和主题库样式。
