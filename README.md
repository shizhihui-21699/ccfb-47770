# 都市报夜班版面分配服务 (Night-Desk Page Allocation Service)

截稿前录入当晚的稿件、图片和已售广告，系统在开印时限内决定**总版数（4 的倍数）**和**每版放什么**，
满足印刷机的物理约束，并按固定的优先级做版式取舍。

## 印刷机理 → 软件规则

| 印刷事实 | 建模方式 |
| --- | --- |
| 对开纸叠成一沓，每纸 4 版，总版数只能是 4 的倍数 | 版数 `N` 恒为 4 的倍数；`N/4` 张纸 |
| 版 `p` 与对应版印在同一张纸的同一面 | 零基版号下对应版恒为 `N-1-p`（见 `PrintingRules.matePage`） |
| 彩色必须落在套色位置，一版彩则对应版跟着彩 | 一张纸的两面各是一个"套色对"（2 版），彩版按对启用，两版同彩同黑 |
| 中心跨版广告只能在最中间两版 | 中间两版 `N/2-1`、`N/2`，它们恰是一对对应版且相邻 |
| 竞品广告不能同版或相邻版 | 同 `competitorGroup` 的广告版号差必须 ≥ 2 |
| 长稿可转版但只能往后转一次 | 一篇稿最多 2 个 placement，续版版号严格大于头版 |
| 开印时限 | 求解器带墙钟时限与节点预算；超时返回当前最优的 `BEST_EFFORT`，不返回半成品 |

## 优化目标（字典序，避免拍脑袋权重）

1. **总版数最少**（从容量下限起，逐档 +4，第一个可行版数即胜出）
2. **已售广告价值最大**（合同收入优先；放不下的广告进入 `droppedAdIds`，绝不静默丢弃）
3. 同广告价值下：**彩版浪费页数最少**（被迫变彩却无彩稿的版面数）
4. 再同：**启用套色对最少**
5. 再同：**转版次数最少**

> 取舍说明：已售广告是确定收入，丢弃是显式失败；而"对应版跟着变彩"是印刷物理的必然，
> 不是可自由避免的浪费。因此广告价值排在彩版浪费之前，彩版指标在同等收入的方案之间再优化。

## 两个求解器

- `BacktrackingSolver`（默认，`LayoutService` 入口）：两阶段分支定界。先排稿件/图片/中心跨版，
  再排可丢弃的普通广告（带剩余价值上界剪枝）。能证明最优时返回 `OPTIMAL`，触限时返回 `BEST_EFFORT`。
- `GreedySolver`（`--greedy`）：有界回溯的快速基线/兜底，几十毫秒给出合法版面，标记为 `BEST_EFFORT`。

每个产出的 `LayoutPlan` 都会再经 `LayoutValidator` 全量复核所有硬约束，测试套件对每个结果同样复核。

## 构建与运行

需要 JDK 17+（本机在 JDK 27 上验证）。

```bash
mvn package
java -jar target/layout-service-1.0.0.jar examples/night-edition.json            # 分支定界
java -jar target/layout-service-1.0.0.jar examples/night-edition.json --greedy   # 快速兜底
```

- 完整 JSON 报告写到 stdout；人读的拼版/套色摘要写到 stderr。
- 输入非法（如彩稿需求超过印刷机套色能力、不可转版稿件单篇超出版容）返回
  `{"status":"INVALID_REQUEST", ...}`，退出码 2；无可行版数退出码 1。

## 输入 JSON 契约

尺寸单位统一为**栏线 (column-lines)**，`pageCapacity` 是单版容量。

```json
{
  "pageCapacity": 200,
  "deadlineMillis": 3000,
  "press": { "minSheets": 1, "maxSheets": 8, "colorPairCapacity": 4 },
  "articles": [
    { "id": "lead", "size": 150, "color": "COLOR_REQUIRED",
      "jumpable": false, "sequence": 0 }
  ],
  "images": [
    { "id": "lead-photo", "size": 90, "color": "COLOR_REQUIRED",
      "articleId": "lead" }
  ],
  "ads": [
    { "id": "center-auto", "size": 60, "rightSize": 60,
      "color": "BLACK_ONLY", "competitorGroup": "auto",
      "centerSpread": true, "value": 1200 },
    { "id": "telco-a", "size": 80, "rightSize": 0,
      "color": "COLOR_REQUIRED", "competitorGroup": "telco",
      "centerSpread": false, "value": 900 }
  ]
}
```

要点：
- `color` 取 `COLOR_REQUIRED` 或 `BLACK_ONLY`；
- 图片的 `articleId` 可选，给出后图片只能落在该稿件首版或之后；
- 中心跨版广告最多一个，用 `rightSize` 给出右版占用；普通广告 `rightSize` 为 0；
- `competitorGroup` 相同的广告互相排斥（同版/相邻版禁止）；`null` 表示无竞品约束；
- `articles.sequence` 小的必须先开版（相等顺序可互换）。

## 输出 JSON 关键字段

`plan.pageCount`（4 的倍数）、`colorPairsEnabled/Needed`、`colorWastedPages`、
`adValuePlaced/totalAdValue`、`jumpCount`、`droppedAdIds`，以及逐版 `pages`（含每个 placement）
和逐张纸的 `sheets`（外/内套色对及其彩版状态）。

## 代码布局

```
model/    不可变领域模型（稿件、图片、广告、版面、套色纸、请求/结果）
engine/   PrintingRules 拼版算术；SearchState 可变搜索态；两个求解器；LayoutValidator 约束复核
json/     零依赖 JSON 解析/序列化与模型映射
service/  LayoutService 门面
app/      CLI 入口
```

## 测试

```bash
mvn test
```

25 个测试覆盖：套色对应版数学、彩版成对与容量、中心跨版定位、竞品隔离、转版仅一次且向后、
广告价值取舍、彩版浪费聚集、图片不早于所属稿件、时限行为、JSON 往返、确定性，以及 40 篇稿件的
大规模拼版在开印时限内仍产出合法版面。
