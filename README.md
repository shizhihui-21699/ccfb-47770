# 都市报夜班版面分配服务（Java）

> 截稿前，编辑把当晚的**稿件、图片、已售广告**录入系统；服务自动决定
> **总版数（只能是 4 的倍数）**和**每版放什么**，在开印时限内给出满足印刷与业务
> 约束、版数最少、彩版不浪费、已售广告全部落版且版位最优的版面方案。

零第三方依赖，JDK 17+ 即可编译运行；自带 170 项断言的自测与 HTTP/CLI 两种入口。

---

## 1. 题目约束 → 本系统的模型映射

| 夜班现场规则 | 系统中的处理 |
| --- | --- |
| 印刷机按对开纸叠成一沓，**总版数只能是 4 的倍数** | 版数 N 只取 `4,8,12,…`；搜索从严格下界向上按 +4 递增，首个可行 N 即最小版数 |
| **彩色版必须落在同一张纸的套色位置** | 每 4 版=一张对开纸，按经典对折拼版定义两个套色对：外侧对 `(4s+1 ↔ 4s+4)`、内侧对 `(4s+2 ↔ 4s+3)`（`press/Imposition`） |
| **一个版要彩，其对应版跟着变彩** | 彩版状态按"套色对"传播：对中任一版有彩色内容，两版都标彩；指标统计彩对数/彩版数/浪费彩版 |
| **中心跨版广告只能落在最中间两版** | 中心广告的候选版位被硬性限定为 `N/2` 与 `N/2+1`，决策类型 `CENTER_SPREAD`，面积按跨两版计 |
| **竞品广告不能在相邻版** | 广告带 `competitorGroup`（如同为 `cola`）；同组任意两条广告的版号集合距离 `≤1`（同版或相邻）即冲突，候选生成时过滤、最终校验器复核 |
| **长稿可以转版，但只能往后转一次** | 长稿 `continuable=true`，决策要么整块单版，要么 `ARTICLE_JUMP=[起版 p, 续版 q]` 且 `q>p`、恰好两个块；短稿禁止拆分 |
| **开印时限内总版数最少** | 严格下界（面积容量 + 竞品分离）+ 递增搜索；DFS 带节点数/墙钟双预算（默认 12 万节点 / 2 秒），预算内返回最优可行方案 |
| **彩版不浪费** | 固定 N 的方案按字典序优化：① 彩版总数（=2×激活彩对）最小 → ② "被对应版带彩、本版无彩色内容"的浪费彩版数最小；候选启发式优先把彩色内容补进已激活彩对的空缺版 |
| **尽量多放已售广告** | 已售广告是合同素材，**100% 必登**（搜索变量全覆盖，缺一条即方案非法）；在此之上用 `广告面积 × 版位权重` 最大化广告版位价值（头版/末版/中心/中缝附近权重更高） |
| 具体版式取舍由实现方决定 | 新增第三级版式目标：**消除整版空白、均衡各版负载**（空版数 → 已用面积平方和），保证产出的是一份版版有内容、负载均匀、可直接交给拼版车间的报纸 |

### 关于面积模型

版面用归一化"版面单位"计量，单版容量 `pageCapacity=100`（可理解为栏×行折算的面积分）。
题目所有难点都在**版级约束**（拼版、套色、跨版、竞品、转版），不涉及像素级二维排砖，
因此一维容量装箱足以精确表达；块面积即该素材在版面上占用的面积。

### 拼版几何（可按报社实际印厂规范调整的"取舍"）

```
每张对开纸(4 版)的对折拼版:
  纸的外侧:  [ P(4s+4) ]  ══ 对折缝 ══  [ P(4s+1) ]   ← 套色对 S?-外
  纸的内侧:  [ P(4s+2) ]  ══ 对折缝 ══  [ P(4s+3) ]   ← 套色对 S?-内
全报中心跨版位: P(N/2) + P(N/2+1)
```

`Imposition` 是唯一的几何事实来源，渲染、搜索、校验、JSON 输出都用它，
若印厂采用不同的拼版配对（例如不同的折手），只需改这一个类。

---

## 2. 算法

```
Edition(素材 + 参数)
   │
   ├─ EditionValidator        输入合法性( id 唯一 / 面积不超容量 / 长稿不超两版 …)
   │
   ├─ 计算最小候选 N0 = roundUp4( max(4, ceil(总面积/容量), maxGroup(2g-1)) )
   │      面积下界: 总面积 ≤ N×容量
   │      竞品下界: g 条两两互斥的竞品在路径上至少占 2g-1 个版
   │
   └─ for N = N0, N0+4, …, UB:
          PlacementSearch(N)
            ├─ 变量排序(约束紧者先): 中心跨版 → 竞品广告 → 长稿 → 彩色素材
            │                        → 普通稿件 → 图片 → 普通广告
            ├─ DFS 回溯: 每个素材生成全部合法候选
            │     · 普通素材: 逐版容量检查
            │     · 长稿: 整块 + 所有 p<q 后转,断点在可行区间取
            │       {端点, 中点, 半幅点}(区间窄时即全枚举)
            │     · 中心广告: 固定中两版,同样枚举跨版分割断点
            │     · 竞品: 与已放置同组广告做距离≤1 过滤
            ├─ 前向剪枝: 剩余总面积 > 总空余; 不可拆素材放不下任一版
            ├─ 候选排序(与目标同向): 彩版聚类分 ≫ 负载均衡(负载平方和) ≫ 广告版位价值
            ├─ 每个叶节点装配方案,按字典序保留最优:
            │     (彩版数 ↑省, 浪费彩版 ↑少, 空版数 ↑少, 负载平方和 ↑小, 广告价值 ↑大)
            └─ 节点/时间预算; 预算耗尽返回已找到最优叶; 无叶则贪心构造兜底
   │
   ├─ 首个 feasible 的 N 即全局最小版数(N0 是严格下界,递增首个可行解必为最优)
   └─ ConstraintValidator     独立复验全部硬约束(任何违例直接抛错,绝不出错版)
```

样例数据（`samples/sample-edition.json`，24 个素材、总面积 848）的实际结果：

- **最小总版数 = 12**（面积下界 9 → 向上取 4 的倍数；N=8 容量仅 800 < 848 不可能）；
- 3 张对开纸；**激活 3 个套色对 → 6 个彩版，浪费彩版 0**；
- 中心跨版汽车广告落在 **P6+P7**（90+90 均衡分割）；
- 可乐组 `COKE@P1 / PEPSI@P4`、乳品组 `YILI@P1 / MENGNIU@P4`，组内距离均为 3（不相邻）；
- 150 单位长稿 `A03` 以 75+75 从 **P2 转版到 P3**（只转一次、向后）；
- 12 个版全部有内容，负载 52–96/100，利用率 70.7%；
- 搜索约 12 万节点、亚秒级返回（自测环境约 0.5s），远在开印时限内。

---

## 3. 目录结构

```
workspace/
├── build.sh                     # 零依赖构建:编译主代码+自测,跑 170 项断言,跑样例并产出 target/sample-plan.json
├── run.sh                       # 便捷运行 CLI(缺编译时自动 build)
├── pom.xml                      # 可选:Maven 方式编译(mvn compile),无第三方依赖
├── samples/
│   └── sample-edition.json      # 当晚样例输入(24 个素材,覆盖全部难点)
├── src/main/java/com/ccfb/press/
│   ├── model/                   # Edition/Article/Photo/Ad/Placement/Block/PageLayout/PlanMetrics...
│   ├── press/Imposition.java    # 对开纸拼版、套色对、对应版、中心两版(唯一几何事实)
│   ├── press/PageValues.java    # 版位商业价值权重
│   ├── engine/                  # LayoutService(入口) / PlacementSearch(DFS) / PlanAssembler
│   │                            # ConstraintValidator(复验) / EditionValidator(输入) / Violation
│   ├── io/Json.java             # 零依赖 JSON 解析/序列化
│   ├── io/EditionCodec.java     # 需求 JSON ↔ Edition、方案 → JSON
│   ├── report/PlanPrinter.java  # 中文终端报告(拼版示意图+负载条+逐版清单)
│   ├── web/LayoutHttpServer.java# JDK 内置 HttpServer 的 REST 服务
│   ├── cli/Main.java            # 命令行入口
│   └── samples/SampleEditions.java # 内置同一份样例(与 JSON 有漂移测试)
└── src/test/java/com/ccfb/press/SelfTest.java  # 自带断言框架的 170 项自测(main 直接运行)
```

---

## 4. 构建与运行

要求 JDK 17+（本机已验证 Homebrew openjdk@17；脚本会自动探测
`JAVA_HOME`、`/opt/homebrew/opt/openjdk@17` 等）。

```bash
# 一键:编译 → 全部自测 → 打印样例文本方案 → 写出 target/sample-plan.json
./build.sh

# 只看样例文本报告
./run.sh samples/sample-edition.json

# 输出 JSON 方案到文件
./run.sh samples/sample-edition.json --json --out /tmp/plan.json

# 启动 HTTP 服务(默认 8080,绑定 127.0.0.1)
./run.sh serve 8080
```

HTTP 调用：

```bash
curl -s http://127.0.0.1:8080/health
curl -s -X POST http://127.0.0.1:8080/v1/layout \
     -H 'Content-Type: application/json' \
     --data-binary @samples/sample-edition.json | jq '.metrics'
```

也可用 Maven：`mvn -q compile`（项目无外部依赖；自测由 `build.sh` 直接运行）。

### 作为领域服务嵌入

核心入口只有一个方法：

```java
LayoutPlan plan = new LayoutService().plan(edition);   // 已含输入校验、最小版数搜索、约束复验
```

`LayoutService` 是纯 Java、无框架依赖的领域服务，外面可以包 Spring Boot / 消息队列 /
夜班编辑台 UI；`LayoutHttpServer` 是使用 JDK 自带 HTTP 服务的参考适配器。

---

## 5. 输入 JSON 格式

```json
{
  "id": "ed-20261205-night",
  "date": "2026-12-05",
  "pageCapacity": 100,
  "config": { "timeBudgetMs": 2000, "nodeBudget": 120000, "maxPages": 96 },
  "articles": [
    { "id": "A03", "title": "深度调查……", "area": 150, "continuable": true }
  ],
  "photos": [
    { "id": "P01", "title": "头版雪景大图", "area": 30, "color": true }
  ],
  "ads": [
    { "id": "AD-COKE", "title": "……", "area": 40, "color": true,
      "brand": "可口可乐", "competitorGroup": "cola", "centerSpread": false },
    { "id": "AD-AUTO", "title": "中心跨版广告", "area": 180, "color": true,
      "brand": "星驰汽车", "competitorGroup": null, "centerSpread": true }
  ]
}
```

- `area`：归一化版面单位，单版容量默认 100；中心跨版广告面积按跨两版计（≤200）。
- `color=true`：彩色内容，强制激活所在套色对（对应版随之变彩）。
- `competitorGroup`：同组广告互为竞品，禁止同版/相邻；`null` 表示无竞品约束。
- `centerSpread=true`：中心跨版广告，只能去最中间两版。
- `continuable=true`：长稿，允许且仅允许向后转一次（两个块）。

输出 JSON 含 `metrics`（版数/彩对/彩版/浪费/空版/均衡/广告价值/耗时/节点）、
`imposition`（每对套色位与彩标）、`pages[].blocks[]`（逐版块）、`placements[]`（每个素材的决策）。

---

## 6. 测试覆盖（`SelfTest`，170 项断言）

`./build.sh` 会编译并运行；失败时退出码非 0。覆盖：

1. **拼版几何**：N=4/8/12 的套色对、对应版、中心两版、4 的倍数取整；
2. **最小版数**：样例 848 面积 → N=12；3 条同组竞品 → 下界 5 取整 N=8，
   并直接对 N=4 做穷尽搜索证明无解（`exhaustive=true, feasible=false`）；
3. **彩版优化**：两条彩图可放进同一套色对的两个对应版 → 彩对 1、彩版 2、浪费 0；
4. **中心跨版**：严格落在 `[N/2, N/2+1]`；
5. **转版规则**：长稿恰两块、续版在后、面积守恒；短稿转版被校验器拒绝；
6. **校验器抓坏方案**：手工构造竞品相邻 / 中心错位 / 超容量，均返回对应违规码；
7. **输入校验**：重复 id、短稿超容量、坏 JSON 均被拒绝；
8. **JSON 往返**：样例文件 ↔ Edition ↔ 方案 JSON 结构完整，Java 样例与 JSON 无漂移；
9. **HTTP 冒烟**：随机端口启动服务，`/health` 200、`POST /v1/layout` 200 且 `pageCount=12`、坏报文 400；
10. **性能**：样例端到端 < 5 秒。

---

## 7. 设计取舍与后续可扩展点

- **搜索完备性 vs 时限**：版数外层按严格下界递增，保证"最小版数"结论；固定 N 内 DFS 对
  版位/普通分配是穷举的，转版与跨版的断点采用"可行区间端点+中点+半幅"代表集
  （区间窄时全枚举），以可控分支数换取时限内的多方案优化；预算耗尽时保留已找到的最优叶，
  并有贪心兜底。夜班素材规模（几十到一两百条）下亚秒完成。
- **目标权重是字典序而非加权和**：版数 → 彩版/浪费 → 均衡/空版 → 广告版位价值，
  避免"多放广告"或"好看"侵蚀"版数最少"这一硬优先级。
- **可扩展**：接入真实栏网格后可把 `area` 换成列×行的二维装箱；`PageValues` 可对接广告价目表；
  `Imposition` 可替换为报社实际折手；搜索可替换为 CP-SAT/ILP（决策模型已全部显式化在
  `PlacementSearch` 的候选生成与 `ConstraintValidator` 中）；HTTP 层可换成 Spring Boot 并加
  编辑台人工拖拽后的方案复验（直接复用 `ConstraintValidator`）。
