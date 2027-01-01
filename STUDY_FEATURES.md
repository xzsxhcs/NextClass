# 学习管理领域模块

本次增加 `domain/StudyModels.kt`，作为课表之外的学习管理基础层。它暂时不改变旧版 `Book` 和 JSON 格式，便于逐步接入现有日程系统。

已覆盖的能力：

- `Assignment` 作业、截止时间、预计耗时、资料链接和完成状态
- `Exam` 考试时间、时长和考试范围
- `CourseProgress` 每门课的主题、作业和学习时长进度
- `GradeTarget` 目标成绩和剩余考核所需成绩计算
- `FocusSession` 番茄钟/专注记录的时长模型
- `StudyPlanner.conflicts` 课程、作业、考试的时间冲突检测
- `StudyPlanner.reversePlan` 根据考试日期和空闲时间生成倒排复习块

下一步接入建议：将这些对象挂到 `Book` 的可选字段中，扩展 `AgendaJson` 的版本化编码，再在 ViewModel 增加学习页面和专注计时器。这样可以保持旧备份继续可读，并让新功能逐步上线。
