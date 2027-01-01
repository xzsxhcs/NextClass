# 课表导入与学期管理

本次加入了可测试的导入基础层：

- `CsvTimetableImporter`：解析学校导出的通用 CSV
- `WebTextTimetableImporter`：从复制的网页文本或简单 HTML 表格提取课表
- `TimetableTextRecognizer`：OCR 供应商接口，后续可接 ML Kit 或系统 OCR
- `LmsTimetableClient`：Moodle、Canvas、Blackboard 的供应商适配接口
- `TimetableDiff`：检测新增、删除和修改课程
- `SemesterArchive`：保存学期快照，支持历史学期归档
- `ImportCoordinator`：统一调度导入和变更检测

安全边界：网页和 LMS 连接器只返回标准化的 `TimetableImportResult`，不会直接写入现有课表。UI 应先展示导入预览和 `TimetableDiff`，再由用户确认合并。OCR 也采用接口隔离，避免把某个云 OCR 厂商绑定到核心领域层。

目前默认提供 CSV 和网页文本解析器。真正的学校教务系统、Moodle、Canvas、Blackboard 需要每所学校的登录方式和接口地址，因此通过 `LmsTimetableClient` 接入，而不是在核心代码中伪造通用登录逻辑。
