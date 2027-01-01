# NextClass 架构速览

## 分层

- `ui`：Jetpack Compose 页面，只通过 ViewModel 发起修改。
- `NextClassViewModel`：状态流、并发写入、导入导出、提醒刷新。
- `domain`：`Book`、`Timetable`、`Event`、重复规则和排课计算。
- `data`：JSON/ICS 编解码、本地文件、迁移和回退。
- `ai`：模型传输、工具调用、时间窗口、变更草案和撤销。

## 关键调用链

```text
MainActivity
  -> NextClassViewModel.reload
  -> AgendaStore.load
  -> AgendaJson.decode
  -> StateFlow
  -> Compose UI
```

```text
Assistant.send
  -> Agent.run
  -> CalendarTools.read / propose
  -> Proposal
  -> 用户确认
  -> NextClassViewModel.change
  -> AgendaStore.save
  -> Reminders.request
```

## 数据边界

日历数据保存在应用私有目录。AI 查询只获得当前授权时间窗口的数据。AI 生成的操作先成为 `Proposal`，只有用户确认后才会调用 `Proposal.commit` 写入 `Book`。保存通过 `AtomicFile` 完成，并保留上一次数据用于恢复。

## 扩展注意事项

新增日历字段时需要同步更新领域模型、`AgendaJson` 的严格校验、导入导出测试、AI 工具描述和 UI 编辑器。新增远端能力时应保持本地日历仍可独立使用，避免把基础功能绑定到网络服务。
