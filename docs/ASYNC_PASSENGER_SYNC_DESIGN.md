# Rail Focus 异步同车同步与车厢人群可视化设计文档

## 当前车厢实现

下文 v1.2 的分层预览与活动白名单说明保留作旧版设计记录。新版车厢使用以下规则。

- 以当前有方向的相邻站区间匹配虚拟列车。右上角统计全部席别，包含本人。只显示本人所在席别，不提供席别切换。
- 选座和车厢号留在本机。客户端只发送席别，按车票保留自己的位置，其他旅客在本机随机入座。
- 同车同步开启且已登录时，客户端在本机匹配专注类别。只有自己的气泡会使用本机保存的完整场景名。同车旅客看到固定类别，未匹配时显示「其他」。
- 面板展开时按区间版本订阅变化，分页取齐同席别名单后再比对上下车。切站、结束旅程、关闭同步或会话超时都会更新人数。
- 侧视时后排气泡叠放，斜拖后每位在座旅客都有独立气泡。新旅客优先补位，仍有空位时从后面调人，保留本人座位。人数超过初始布局容量后按需逐排增加座位。
- 默认从侧面观察车厢，横滑浏览不同位置，斜拖改变视角。松手后保持当前角度，拖回侧视附近时轻轻吸附，保留横向浏览的位置。开启减弱动效时直接吸附。
- 完成页使用下车回执的 `journeyPeerCount`。上车时和途中同向同区间相遇的所有席别旅客，按账号去重且排除本人，离车不扣减。下车回执不可用时只取本趟最近已确认的累计数，未知或为零时显示到站问候。

### 本机匹配和车厢展示

[PassengerActivityMapper](../app/src/main/java/com/hsr/railfocus/domain/model/PassengerActivityMapper.kt) 在本机读取完整场景名，编辑预览和开始旅程使用同一套匹配规则。改名后即使保留了原来的图标和预设 ID，也只按新名称匹配。

| 本机场景名示例 | 同步活动码 | 其他旅客看到的名称 |
| --- | --- | --- |
| 睡前看书、英语阅读 | `read` | 阅读 |
| 写作业、刷题 | `learn` | 学习 |
| 写小说、记笔记 | `write` | 写作 |
| 个人计划 | `other` | 其他 |

上车、心跳、换站、长轮询和翻页请求中，专注场景只传 `activityCode`。请求不包含场景原名、截断片段或气泡文字。

本人的气泡直接读取当前旅程的本机场景名。其他旅客的气泡和动作只从活动码对应的 [PassengerActivity](../app/src/main/java/com/hsr/railfocus/domain/model/PassengerPresenceModels.kt) 生成。未知或缺失的活动码归为「其他」。

## 旧版设计记录

> **文档状态**：已定稿（v1.2，腾讯云 2C2G + Go 纯内存架构定稿）  
> **适用版本**：Rail Focus v3.x+  
> **前置参考**：[COMPANION_PASSENGER_DESIGN.md](./COMPANION_PASSENGER_DESIGN.md)、[REAL_COMPANION_PASSENGER_DESIGN.md](./REAL_COMPANION_PASSENGER_DESIGN.md)  
> **已拍板核心决策**：
> - **首版后端方案**：腾讯云轻量应用服务器 **2C2G** + **Go 纯内存单二进制** + **Caddy 自动 HTTPS**（大陆节点约 ¥38~99/年需免费 ICP 备案，中国香港节点约 ¥24~34/月免备案；固定包年/包月无按次焦虑，同生态后续无缝接腾讯云天御文本审核）
> - **匹配口径**：分层真实匹配（L1 同区间优先 → L2 同线路/同发车站 → L3 全国在途，100% 实时不造假）
> - **UI 入口形态**：默认收起为顶部同车胶囊，点击展开车厢人群气泡舞台（不占地图空间）
> - **未来独立动画风格**：极简扁平/几何矢量动画（Compose Canvas 代码绘制，融入 Material 3 Expressive，零包体增长）
> - **未来轻互动演进**：V1 活动状态泡泡 → V2 官方表情包 & 预设快捷语（零审核风险）→ V3 短文字气泡（≤ 16~20 字、自动过期、接入服务端内容安全审核与举报屏蔽）

---

## 1. 背景与核心目标

### 1.1 我们要做什么

在 Rail Focus 现有的高铁专注旅程基础上，构建一套**轻量、低耗、真实可感知的“异步同车同步系统”**：

1. **上车即见同车人数**：当用户在 `X` 车站上车发车时，可以看到当前有多少位真实旅客正和自己同乘一趟列车（或同一区段）。
2. **上下车动态同步**：旅途中无论其他旅客中途上车/提前下车，还是列车经过停靠站切换区段，车上人数都会异步同步并给出极克制的进出站感知。
3. **人群专注状态气泡可视化**：在界面上直观看到车厢里大家大概正在做什么（基于各自设置的专注模式，如编程、学习、看视频、打游戏、阅读等），视觉形态类似**一群安静专注的小人，头顶漂浮着各自的状态对话泡泡**。
4. **面向未来的独立动画扩展**：提前设计插件化的活动视觉架构，后续为高频专注场景（**编程、视频、游戏**等）逐步接入专属独立动作动画（如敲键盘、看屏幕、搓手柄），而不需要推翻底层同步协议与 UI 框架。

### 1.2 设计红线（保持 Rail Focus 的调性）

- **克制轻互动，拒绝聊天室化**：不引入私信、好友、历史聊天记录或刷屏弹幕；未来即使支持表情包与简短文字，也严格做成**头顶临时气泡（几十秒后自动淡出恢复专注状态）**，保持安静自习车厢氛围。
- **离线零阻塞**：专注计时是纯本地核心能力。同步服务任何时候断网、超时、限流，都不能影响发车、计时、到站或结算，静默降级为“独享包车”。
- **分阶段合规护栏**：V1/V2 仅传输白名单枚举（活动码、官方表情包 ID、预设短语），零 UGC 风险；V3 开放自由短文字时，必须配套服务端内容安全审核、冷却限频、举报与一键屏蔽（详见第 5.3 节）。
- **严控包体积与电量**：Rail Focus 面向直装 APK 分发且常亮屏 1~2 小时，客户端不引入重型 BaaS/IM SDK，动画支持低帧率节流与自动休眠。

---

## 2. 核心决策：需要服务器吗？有没有免费方案？

### 2.1 到底需不需要服务器？

**结论：需要极轻量的“云端状态中继”，但完全不需要自己花钱买传统云服务器（ECS）运维。**

- **为什么不能纯客户端 / P2P？**
  - 跨设备发现“谁现在和我同在南京南→上海虹桥”必须有一个公共汇合点；
  - 移动网络（4G/5G NAT）下直连 P2P 穿透失败率极高，且 Android 后台保活限制与电量消耗会导致体验极差。
- **为什么不需要买传统云服务器？**
  - 我们的业务模型极其简单：**只有临时在线态（Ephemeral Presence）**，不存聊天记录、不存大文件、不需要复杂事务，单次请求 JSON 不足 1 KB。
  - 按每 45 秒心跳一次估算：1 个用户专注 1 小时 ≈ **80 次请求**；哪怕月活 500 人、每人每月专注 20 小时，总请求量也只有约 **80 万次/月**（初期可能只有几千~几万次/月）。这完全落在多家 Serverless / BaaS 平台的**免费层**内。

### 2.2 国内直连优先：轻量免费起步 + 平滑付费方案对比（2026 实测口径）

既然**接受超额后按需付费**，核心诉求就变成：**① 中国大陆三网直连稳定快 ② 极轻量免重运维 ③ 价格透明可控 ④ 避开国内备案/网关坑**。

| 方案 | 起步免费额度 | 超额后付费成本 | 中国大陆直连体验 | 是否需要自己 ICP 备案域名 | 轻量与维护度 | 综合推荐 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **方案 1：MemFire Cloud（国内版 Supabase）** | 提供个人免费版应用（可先 0 元跑通联调与小规模上线） | 阶梯极清晰：<br>• 入门版 **¥29.9/月**（20 万次调用）<br>• 基础版 **¥99.9/月**（500 万次调用）<br>• 支持**超限按量**（¥0.5/万次、¥0.8/GB），不停服 | **阿里云国内多线 BGP 直连，延迟 15~30ms，极稳** | **不需要**（直接调用平台分配的 HTTPS PostgREST 接口） | **最轻量**：1 张表 + 2 个 SQL RPC 函数，**零后端代码、零服务器运维** | **★★★★★ 无备案域名时的首选（最快 1 天上线）** |
| **方案 2：国内轻量应用服务器 + Go 单体内存服务** | 无（新客/常规 **¥38~99 / 年**，折合 ¥3~8/月） | **固定包年封顶**（2C2G + 200GB~1TB 流量，无论 50 万还是 1000 万次调用都不再加钱） | **阿里云/腾讯云国内机房直连，延迟 15~30ms** | 生产环境 HTTPS 建议用**已备案域名**（走 IP+自签或无备案域名易受阻） | **极轻量**：约 200 行 Go 代码编译为单个二进制，活跃乘客全放内存 Map，**连数据库都不用装**，占用 < 30 MB 内存 | **★★★★★ 有已备案域名时性价比之王（长期月均 < ¥10）** |
| **方案 3：阿里云函数计算 FC + 表格存储/数据库** | 常态月免费 **100 万次调用** + 40 万 GB-s | 超额按量付费，轻量场景每月几元~十几元 | **国内机房直连极速** | **必须**（FC 默认域名仅限测试，生产环境需绑定已完成阿里云备案的自定义域名） | 中（需配置函数 + 存储两套资源 + 域名/证书） | **★★★☆☆ 适合已重度使用阿里云生态的开发者** |
| **方案 4：Cloudflare Workers + SQLite Durable Objects** | **每天 10 万次请求**、10 万 SQL 行写（每日重置） | Paid 套餐 **$5/月（约 ¥36/月）**，含 100 万次起，极便宜 | 海外节点；`*.workers.dev` 易受阻，需绑自定义域名；**晚高峰国内部分运营商偶发抖动（150~350ms）** | **不需要国内备案**（只需买个几十元/年的普通域名） | 轻（约 150 行 TS Worker，免运维，永不休眠） | **★★★★☆ 不想备案且想极致压低超额成本的备选** |
| **方案 5：腾讯云开发 CloudBase** | 免费体验版月赠 3000 资源点 | 个人/标准版套餐 + 超限按量 | 国内极速 | **免费版不支持开启 HTTP 网关**；生产环境 HTTP 网关同样需已备案自定义域名 | 中（偏向微信小程序生态，Android 纯 HTTP 接入不如前两项顺手） | **★★☆☆☆ 非小程序优先不推荐** |

### 2.3 有域名时的最优落地路径（含“域名实名 vs ICP 备案”说明）

> **常见误区提示**：买域名时做的身份证验证叫 **「域名实名认证」**，不等于 **「ICP 备案」**。  
> 只有把域名指向**中国大陆境内服务器**（如阿里云/腾讯云北京、上海、杭州等节点）时，才需要通过云厂商向工信部提交免费 ICP 备案（通常审核 5~15 个工作日，通过后获得 `X ICP备xxxxxxxx号`）。指向中国香港节点或 Cloudflare 边缘节点均**不需要 ICP 备案**。  
> **专属域名选型避坑（面向未来国内收费）**：建议为产品单独注册专属域名并规划子域名（`sync.` 同步、`api.` 支付/会员、主域名放官网与隐私政策）。**后缀首选 `.com` 或 `.cn`**，且建议在国内注册商（阿里云/腾讯云）购买：平时把 DNS 托管给 Cloudflare 免备案用 Workers；未来若需国内 ICP 备案、上架国内商店或接微信/支付宝回调，支持备案且免去跨国转入。避免选 `.app` / `.dev` / `.io` / `.ai` 等暂不支持大陆 ICP 备案的后缀。

因为客户端使用自有域名（如 `sync.yourdomain.com`）对接统一 REST 协议，所以可以实现 **“今天免备案上线，未来 DNS 一键无感迁移（App 零改版）”**：

1. **立即可用 · 免备案路线（推荐快速起步）**
   - **选项 1A：Cloudflare Workers + SQLite Durable Objects**（绑自有域名 `sync.yourdomain.com`）  
     每日 10 万次免费请求、永不休眠、超额仅 `$5/月`（约 ¥36/月），零服务器运维；国内大部分网络延迟约 120~250ms，对 45 秒异步心跳几乎无感。
   - **选项 1B：中国香港轻量应用服务器 + Go 纯内存单二进制**（约 ¥24~34/月）  
     免备案且国内直连更稳（延迟 40~80ms），无需数据库，200 行 Go 代码即可抗上万在线。
2. **长期最优 · 已备案大陆节点路线**
   - 若愿意花 1~2 周走一遍免费 ICP 备案（或后续用户量起来后再备）：切到 **大陆 2C2G 轻量应用服务器（¥38~99/年）+ Go 纯内存单二进制**，国内延迟降至 15~30ms、费用按年封顶。只需把 `sync.yourdomain.com` 的 DNS 解析切过去即可，**已安装的 App 无需发版更新**！

### 2.4 关键架构防线：客户端“后端无关”抽象（零锁定）

无论选路线 A 还是路线 B，**Android 客户端绝对不引入任何云厂商重型 SDK**（如 Supabase/Firebase/CloudBase SDK）：

- 复用项目现有的 [XiaomiWeatherApi.kt](../app/src/main/java/com/hsr/railfocus/data/remote/weather/XiaomiWeatherApi.kt) 风格：纯原生 `HttpURLConnection` + 项目已有的 `kotlinx.serialization.json`。
- 客户端只依赖一个极简接口 `PassengerSyncApi`（仅 `sync` 与 `alight` 两个 HTTP POST 请求）。
- **收益**：
  1. **APK 体积增量 ≈ 0 KB**；
  2. 以后如果从 MemFire Cloud 迁移到自建 Go 服务（或反向迁移），**Android 端只改 1 个 Base URL 和请求头配置，业务代码与 UI 零改动**。

---

## 3. “异步同步”系统架构设计

### 3.1 为什么采用“异步同步”而不是 WebSocket 长连接？

| 维度 | 传统 WebSocket 实时长连接 | 异步事件触发 + 稀疏心跳（推荐） |
| :--- | :--- | :--- |
| **免费层承载力** | Supabase/BaaS 免费层通常限 100~200 并发连接，极易打满 | 无持久连接占用，免费层可轻松支撑数千日活 |
| **Android 耗电与保活** | 手机息屏/切后台易断连，频繁重连耗电 | 前台 45s 一次轻量 POST；后台/息屏自动降频至 90s 或仅保活不拉明细 |
| **产品体感** | 毫秒级同步对“专注自习室”毫无必要，甚至过于躁动 | 几十秒级的柔和平滑刷新反而更像真实高铁车厢的静谧流动 |
| **实现复杂度** | 断线重连、心跳帧、状态对齐复杂 | 标准 HTTP 无状态幂等请求，逻辑极简、易于单测 |

### 3.2 整体架构与数据流

```mermaid
flowchart LR
    subgraph Android["Android 客户端 (RailFocus)"]
        Timer["JourneyTimerService\n(发车/过站/暂停/完成)"]
        Pref["UserPreferencesRepository\n(同步开关 / 匿名ID)"]
        Coord["PassengerSyncCoordinator\n(节流调度 + 本地Diff)"]
        Api["PassengerSyncApi\n(HttpURLConnection + JSON)"]
        VM["FocusSessionViewModel"]
        UI["车厢人群气泡舞台\n& 独立动画渲染层"]
    end

    subgraph Cloud["云端轻量中继 (0元 Serverless / BaaS)"]
        EP["3个无状态接口\n/board  /sync  /alight"]
        Store["活跃会话表 / 房间状态\n(TTL = 120s 自动过期)"]
    end

    Timer -->|"progress / stationArrival / state"| Coord
    Pref -->|"syncEnabled"| Coord
    Coord --> Api
    Api <-->|"HTTPS JSON (<1KB)"| EP
    EP <--> Store
    Coord -->|"TrainRoomSnapshot + DeltaEvents"| VM
    VM --> UI
```

### 3.3 生命周期与同步节奏（事件驱动 + 稀疏心跳）

```mermaid
sequenceDiagram
    participant U as 旅客客户端 (FocusTimer)
    participant S as 云端中继 (Serverless/DB)

    Note over U: 在 X 站检票上车 (StartJourney)
    U->>S: POST /board (roomKey, from/to, activityCode)
    S-->>U: 返回当前同车快照 (totalCount + 乘客活动采样)
    Note over U: 展示「同车 X 人」+ 车厢人群气泡

    loop 专注行驶中
        alt 常规保活（前台每 45s / 后台每 90s）
            U->>S: POST /sync (续期 TTL=120s, 可选附带拉取快照)
            S-->>U: 返回最新快照（后台模式可只返回 count 省流量）
        else 触发即时事件（过站换段 / 切换专注模式）
            U->>S: POST /sync (更新 segmentKey 或 activityCode，防抖 2s)
            S-->>U: 返回新区段同车快照
            Note over U: 本地对比前后集合 -> 派发「上车/下车」微提示
        end
    end

    Note over U: 到达终点站或手动取消 (Complete / Cancel)
    U->>S: POST /alight (立刻移除自身会话)
    Note over S: 若客户端异常闪退未发 /alight，<br/>120s TTL 到期后自动剔除，绝不产生僵尸人数
```

### 3.4 核心难点：什么是“同一辆车”？如何避免冷启动“空车”？

这是整个系统最关键的产品设计点。中国高铁网络在 RailFocus 中有数百个车站、上千条区段边（`PathResult.PathEdge`）。用户刚起步时，如果严格要求「同一时刻、同一物理边 `A->B`」，99% 的时间车厢里都只有自己 1 个人。

因此推荐设计 **“真实分层匹配漏斗（Tiered Matching）”**——**所有数据 100% 真实，绝不造假人数**，仅通过扩大空间/路线聚合粒度让同乘感知更丰满：

1. **第一层（L1）：精准同区间（优先）**
   - 匹配键：`segmentKey = "${currentFromId}->${currentToId}"`（例如 `南京南->镇江南`）。
   - 体验语义：*“当前区间同车 X 人”*，最贴近“在同一辆车上”。
   - 过站联动：列车从 `南京南->镇江南` 进入 `镇江南->常州北` 时，自动切换 `segmentKey`，自然产生“镇江南站有人上车/下车”的真实变动。
2. **第二层（L2）：同线路 / 同发车站聚合（当 L1 人数 < 阈值，如 < 3 人时补充或可切换视图）**
   - 匹配键：`lineKey = currentEdge.lineName`（RailFocus 的 `PathEdge` 已有 `lineName` 字段，如“京沪高铁”！）或 `hubKey = startStation.id`（同从 `X` 站上车）。
   - 体验语义：清晰标注为 *“同在京沪高铁 · X 人同行”* 或 *“同从南京南出发 · X 人”*，**诚实透明，不冒充同区间**。
3. **第三层（L3，可选产品策略）：全路网车厢 / 24h 时空回响**
   - **选项 3A（全路网兜底）**：若同线也没人，顶部胶囊可折叠显示 *“此刻全国铁路网上共有 N 人正在专注”*，点击展开看大家在干嘛。
   - **选项 3B（软异步“时空回响”）**：如果产品想要强化“异步”概念（类似《死亡搁浅》/《风之旅人》的异步同行），可以在纯实时人数不足时，拉取**最近 24 小时内同样从该站/该段坐车专注过的真实旅客残影**，用半透明样式明确标示“今日曾同路”，与实心“正在同车”区分开。

> **建议**：MVP 阶段采用 **L1（同区间）+ L2（同线路/同站）+ L3A（全国在途总览）**，完全基于实时在线态，实现简单且诚实；L3B（24h 时空回响）可在二期视真实留存数据决定是否开启。

### 3.5 上车 / 下车人数变化判定（本地 Diff）

服务端无需维护复杂的推送队列，只需每次 `/sync` 返回当前房间的活跃乘客列表（上限采样，例如最多 24 个代表个体 + 全量按活动分组计数）：

- 客户端持有上一次快照的 `peerIds: Set<String>` 和 `totalCount: Int`。
- 收到新快照后：
  - `boardedIds = newIds - oldIds` → 新增小人从车门方向滑入动画；
  - `alightedIds = oldIds - newIds` → 离开小人平滑淡出；
  - 若 `totalCount` 超过采样上限（比如 24 人以上），通过 `deltaCount = newTotal - oldTotal` 补充人数跳动。
- **防刷屏节流**：行驶途中不频繁弹文字提示，仅平滑变化人数和车厢小人；当列车经过停靠站（`JourneyTimerService.stationArrival`）或累计变动显著时，在顶部状态胶囊短暂浮现 3 秒极轻提示，如：*“南京南站 · 2 人上车，1 人下车”*。

---

## 4. 数据模型、接口协议与隐私安全

### 4.1 账号鉴权与对外匿名机制

- **登录门控（详见 [ACCOUNT_AND_AUTH_DESIGN.md](./ACCOUNT_AND_AUTH_DESIGN.md)）**：纯本地专注无需登录；**查看并参与同车人数/车厢人群泡泡同步必须注册/登录账号**，所有 `/v1/presence/*` 请求均需携带 `Authorization: Bearer <accessToken>`。
- **对外严格匿名**：虽然服务端通过 JWT 识别真实 `userId`（用于防刷、多端去重与未来会员权益），但向其他乘客下发的 `peers` 中**绝不包含邮箱、手机号、真实账号 ID、手账内容或自定义专注名原文**，仅含临时 `sessionId`、白名单 `activityCode`、起终点与装饰性 `avatarSeed`。

### 4.2 关键避坑：专注模式同步与 UGC 安全合规

RailFocus 的 `FocusType`（[FocusType.kt](../app/src/main/java/com/hsr/railfocus/domain/model/FocusType.kt)）允许用户在设置里自定义专注名称（`displayName`）。  
**如果直接把用户输入的自由字符串同步给其他陌生用户，就构成了公开 UGC 信息发布，存在违禁词、广告刷屏与国内合规风险。**

**解决方案：标准化活动枚举 `activityCode`（协议只传白名单枚举）**

| `activityCode` | 展示短词 | 映射来源（默认 `FocusType.id` 或 `iconName`） | 未来独立动画规划 |
| :--- | :--- | :--- | :--- |
| `code` | 编程 | `id="code"` 或图标 `Code` / `Terminal` / `Laptop` / `Computer` | 敲键盘 + 屏幕代码流光（首批） |
| `video` | 视频 | 图标 `Movie` / `Camera` / `Photography` / 预设“视频” | 看屏幕 / 播放波纹（首批） |
| `game` | 游戏 | 图标 `Game`（`SportsEsports`）/ 预设“游戏” | 握柄操作 + 像素特效（首批） |
| `learn` | 学习 | `id="learn"` 或图标 `Learn` / `Math` | 记笔记 / 翻课本 |
| `work` | 工作 | `id="work"` 或图标 `Work` / `Coffee` | 办公桌 / 咖啡热气 |
| `read` | 阅读 | `id="read"` 或图标 `Read` | 翻书动效 |
| `research` | 研究 | `id="research"` 或图标 `Research` / `Mind` | 思考灯泡微亮 |
| `write` | 写作 | 图标 `Pen` / `Art` / `Palette` | 执笔书写 |
| `music` | 音乐 | 图标 `Music` | 耳机音符飘动 |
| `other` | 专注中 | 其余未命中自定义类型 | 静坐看窗外（通用兜底动画） |

> 顺便可在 `FocusType.DEFAULT_LIST` 或快速场景中补齐/保留“视频”“游戏”等常用图标映射（`FocusTypeIcons.ICON_MAP` 里其实已经内置了 `"Game"` 和 `"Movie"` 图标！）。用户本地依然可以看到自己起的名字（比如“赶毕设论文”），但同步到车厢气泡时安全映射为 `learn`（学习）或 `write`（写作）。

### 4.3 服务端表结构（PostgreSQL / SQLite 通用）

```sql
CREATE TABLE active_passenger_sessions (
    session_id       TEXT PRIMARY KEY,          -- 本次专注会话 UUID
    client_hash      TEXT NOT NULL,             -- 匿名客户端 ID 的短哈希（用于去重防单机刷屏）
    segment_key      TEXT NOT NULL,             -- 当前物理区段，如 "南京南->镇江南"
    line_key         TEXT NOT NULL,             -- 当前线路名，如 "京沪高铁"
    start_station_id TEXT NOT NULL,             -- 上车站 ID，如 "南京南"
    end_station_id   TEXT NOT NULL,             -- 终点站 ID，如 "上海虹桥"
    activity_code    TEXT NOT NULL DEFAULT 'other', -- 白名单活动码（code/video/game/...）
    avatar_seed      SMALLINT NOT NULL,         -- 0~15 随机形象外观种子（发色/衣服色调，纯装饰）
    -- 预留 V2/V3 临时气泡字段（V1 均为 NULL，后续零迁移成本直接启用）
    bubble_kind      TEXT,                      -- NULL | 'sticker' | 'preset_text' | 'short_text'
    bubble_payload   TEXT,                      -- stickerId（如 'cheer'）或经审核的 ≤20 字短文本
    bubble_expires_at TIMESTAMPTZ,              -- 气泡过期时间（如发送后 60~120s 自动失效）
    boarded_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at       TIMESTAMPTZ NOT NULL       -- 过期时间 = NOW() + 120s
);

CREATE INDEX idx_aps_segment_exp ON active_passenger_sessions (segment_key, expires_at);
CREATE INDEX idx_aps_line_exp    ON active_passenger_sessions (line_key, expires_at);
CREATE INDEX idx_aps_expires     ON active_passenger_sessions (expires_at);
```

### 4.4 极简 REST API 协议设计（单包 < 1 KB）

为了压缩请求次数，**“上报自身状态 + 拉取最新同车快照”合并为同一次 HTTP 请求**（即 `/board` 和 `/sync` 都会直接返回房间快照，一次往返完成双工同步！）。

#### 1. 上车 / 心跳同步：`POST /v1/presence/sync`（`action: "board" | "heartbeat" | "segment_change" | "activity_change"`）

**请求体：**
```json
{
  "action": "board",
  "sessionId": "8f2a9c10-...",
  "clientHash": "a7b39e1c",
  "segmentKey": "南京南->镇江南",
  "lineKey": "京沪高铁",
  "startStationId": "南京南",
  "endStationId": "上海虹桥",
  "activityCode": "code",
  "avatarSeed": 5,
  "includePeers": true
}
```

**响应体：**
```json
{
  "serverTimeMs": 1797936000000,
  "nextPollSec": 45,
  "scope": "segment",
  "scopeLabel": "南京南 → 镇江南",
  "totalCount": 14,
  "activityCounts": {
    "code": 5,
    "learn": 4,
    "video": 2,
    "game": 2,
    "read": 1
  },
  "peers": [
    {
      "sessionId": "c19d...",
      "activityCode": "code",
      "avatarSeed": 2,
      "startStationId": "北京南",
      "endStationId": "上海虹桥",
      "isSelf": false
    },
    {
      "sessionId": "e42b...",
      "activityCode": "game",
      "avatarSeed": 9,
      "startStationId": "南京南",
      "endStationId": "苏州北",
      "isSelf": false,
      "bubble": {
        "kind": "sticker",
        "payload": "cheer",
        "expiresAtMs": 1797936060000
      }
    }
  ]
}
```
> 注：`bubble` 为 **V2/V3 可选预留字段**（V1 返回 `null` 或省略）。客户端 `Json { ignoreUnknownKeys = true }` 解析，确保老版本客户端未来收到新字段完全向前兼容不崩溃。
- **亮点**：服务端返回 `nextPollSec` 字段，支持**动态背压调控**——如果某天 App 突然爆火流量激增，服务端只需把 `nextPollSec` 从 `45` 调大到 `90` 或 `120`，即可瞬间削峰 50%+，零发版避免打爆免费额度！
- **后台省流模式**：App 退到后台或锁屏时，`includePeers = false`，只保活 TTL 并返回精简的 `totalCount`，省电省流量。

#### 2. 下车：`POST /v1/presence/alight`

```json
{
  "sessionId": "8f2a9c10-..."
}
```
- 客户端发车结束/取消时 Fire-and-forget 发送，超时 3 秒直接放弃，不阻塞结算页弹出。

---

## 5. 车厢人群泡泡 UI 与未来独立动画架构

### 5.1 V1 视觉呈现：车厢人群 + 头顶对话泡泡

结合现有 [FocusSessionScreen.kt](../app/src/main/java/com/hsr/railfocus/ui/focus/FocusSessionScreen.kt) 与 [FocusHud.kt](../app/src/main/java/com/hsr/railfocus/ui/focus/FocusHud.kt) 的 Material 3 Expressive 布局，提供**两级克制呈现**：

1. **常态折叠态（顶部语境胶囊旁 / 底部卡片上沿）**
   - 极简胶囊：`[ 🚆 同车 14 人 · 💻 5  🎬 2  🎮 2 ]`（无同乘时显示 `[ 🚆 独享本车 ]`）。
   - 遵循 `isPureMode`（纯净模式）自动隐藏，不抢占地图与倒计时焦点。
2. **展开态 / 车厢人群小舞台（Carriage Crowd Stage）**
   - 既可作为地图与底部计时卡片之间的**轻量横条小舞台**（高度约 88~112 dp，可折叠），也可点击胶囊弹出半透明 `ModalBottomSheet` 查看完整车厢概览：
   ```text
   ┌──────────────────────────────────────────────────────────┐
   │  同车 14 人 · 南京南 → 镇江南              [展开分布 ▾]   │
   │                                                          │
   │   (💻 编程)    (🎬 视频)    (🎮 游戏)    (📖 阅读)  (💻 你)│
   │     ●           ●           ●           ●        ◉      │
   │    /|\         /|\         /|\         /|\      /|\     │
   │  ══════════════════════ 车厢地面/座椅线 ═════════════════ │
   │   💻编程 5   📚学习 4   🎬视频 2   🎮游戏 2   📖阅读 1    │
   └──────────────────────────────────────────────────────────┘
   ```
   - **头顶对话泡泡细节**：
     - 小巧的圆角气泡 + 底部三角小尾巴，底色复用对应活动色调的 `containerColor`（柔和低饱和度，适配深色/浅色主题）；
     - 气泡内容：`[活动图标] + [2字短词]`（如 `💻 编程`、`🎮 游戏`、`🎬 视频`）；
     - 轻微错峰上下悬浮（呼吸振幅 2~3 dp，每个小人相位错开，不齐步晃动造成眩晕）。
   - **人数过多时的防拥挤采样策略（Crowd Layout Engine）**：
     - 舞台最多同时渲染 **8~10 个代表小人**（保证手机窄屏不重叠、低功耗）：
       - 自己固定占位 1 个（带柔和描边光环，标识“你”）；
       - 其余 7~9 个槽位按 `activityCounts` 占比加权分配，保证每种热门活动至少出现 1 个代表小人；
       - 底部聚合栏展示精确全量分类统计（如 `💻 5 · 📚 4 · 🎬 2 · 🎮 2`）。
   - **进出站微动效**：
     - 新上车小人从右侧滑入 + 淡入；下车小人向右侧淡出；
     - 用户自己切换专注模式时，自己头顶气泡立即做弹簧缩放切换（`Motion.Base`），同时异步通知云端。

### 5.2 面向未来的独立动画架构（编程 / 视频 / 游戏等）

为了让未来加入**编程、视频、游戏**等独立动画时**完全不改同步协议、不改 ViewModel、不改布局容器**，从第一版就建立 **Activity Visual Registry（活动视觉注册表）** 分层抽象：

```kotlin
/**
 * 活动视觉与动画槽位定义（面向未来插件化扩展）
 */
data class ActivityVisualSpec(
    val activityCode: String,          // "code" | "video" | "game" | ...
    val shortLabel: String,            // "编程" | "视频" | "游戏"
    val iconName: String,              // 复用 FocusTypeIcons.ICON_MAP
    val accentColorHex: Long,
    val bubbleStyle: BubbleMotionStyle, // V1 气泡微动效（如光标闪烁/波纹/手柄脉冲）
    val characterRenderer: CharacterAnimationSpec, // V2+ 人物独立动画规格
)

sealed interface CharacterAnimationSpec {
    /** V1 默认：极简矢量小人剪影 + 柔和呼吸 */
    data object MinimalSilhouette : CharacterAnimationSpec

    /** V2+ 路线 A：Compose Canvas 矢量程序化独立动画（零图片体积、完美适配主题色） */
    data class ComposeVectorMotion(val motionId: String) : CharacterAnimationSpec

    /** V2+ 路线 B：轻量像素/扁平帧精灵图（Sprite Sheet，按帧步进，极低 CPU） */
    data class SpriteSheetMotion(
        val assetPath: String,
        val frameCount: Int,
        val fps: Int = 12,
    ) : CharacterAnimationSpec

    /** V2+ 路线 C：Lottie / Rive 独立骨骼矢量动画（美术表现力上限最高） */
    data class LottieMotion(val assetResOrPath: String) : CharacterAnimationSpec
}
```

#### 独立动画实现方案对比与建议

| 独立动画技术 | 单动画体积 | 主题色适配 | 亮屏长时耗电 | 美术/制作门槛 | 推荐场景 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Compose Canvas 矢量代码动画** | **< 2 KB**（纯代码） | **100% 跟随 Material 3 动态取色** | 极低（可控帧率） | 适合极简几何/火柴人/剪影风 | **V1.5 气泡微效 + 极简小人动作**（如敲键盘双臂起伏、屏幕微光闪烁、手柄跳动） |
| **像素/扁平 Sprite Sheet 帧动画** | **10~40 KB/套**（WebP） | 中（可用着色滤镜） | **极低**（10~12 FPS 极省电） | 低（Aseprite / AI 生成像素序列图很容易出彩） | **V2 强烈推荐**：复古铁道/像素风“敲代码、看视频、打游戏”小人极具辨识度！ |
| **Lottie (`lottie-compose`)** | 30~150 KB/套 + SDK ~500 KB | 较弱（需动态属性回调） | 中（复杂矢量路径每帧重绘耗 GPU） | 需 AE/Bodymovin 或现成 LottieFiles 素材 | 仅当确定走精致扁平插画风且接受引入库时选用 |

#### 独立动画功耗与体验护栏（必须内置）

1. **低帧率节流**：小人休闲循环动画锁在 **12~20 FPS**（而非 60 FPS），视觉上足够俏皮自然，且大幅降低 1~2 小时亮屏时的发热与耗电。
2. **生命周期自动冻结**：通过 `LocalLifecycleOwner` + `repeatOnLifecycle(STARTED)` 控制动画循环；App 切后台、进入纯净模式、或者系统开启减少动效（`LocalReduceMotion.current == true`）时，自动退化为静态第一帧。
3. **懒加载与降级**：注册表中未实现独立动画的新活动，自动回落到 `MinimalSilhouette`（通用静坐剪影 + 头顶对话泡泡），保证功能完整。

---

### 5.3 未来轻互动扩展：表情包与简短文字（V2 / V3 预留设计）

为了让以后加入**表情包**和**简短文字**时无需重写同步协议和气泡 UI，提前在三个层面做好预留：

#### 1. 头顶气泡内容多态模型（`PassengerBubble`）

```kotlin
sealed interface PassengerBubble {
    /** V1 默认：常驻展示当前专注分类（如 💻 编程） */
    data class ActivityTag(val activityCode: String) : PassengerBubble

    /** V2 表情包/贴纸：发送后临时覆盖头顶 30~60s，到期自动淡出恢复 ActivityTag */
    data class Sticker(val stickerId: String, val expiresAtMs: Long) : PassengerBubble

    /** V2 预设快捷短语：白名单短句（如“冲最后半小时！”、“刚上车~”），零审核风险 */
    data class PresetPhrase(val phraseId: String, val expiresAtMs: Long) : PassengerBubble

    /** V3 自由简短文字：≤ 16~20 字临时留言，60~120s 自动过期不留历史 */
    data class ShortText(val text: String, val expiresAtMs: Long) : PassengerBubble
}
```

#### 2. 同步节奏自适应（兼顾省电与互动实时感）

- **默认收起态（专注中）**：维持 **45s（前台）/ 90s（后台）** 异步心跳，极致省电省额度。
- **展开车厢舞台 / 刚发完表情包时**：`PassengerSyncCoordinator` 收到 `isStageExpanded = true` 后，可自动切换为：
  - **轻量版（V2）**：HTTP 轮询临时提频至 **8~12 秒**（收起面板立刻降回 45 秒）；
  - **丝滑版（V3）**：在 Go 服务端新增按需 WebSocket 端点（`/v1/presence/ws`）——**仅在用户展开车厢舞台期间建立连接**，实时秒看表情包与短文字弹出；面板一收起即断开。Go 单个 goroutine 极轻量，2C2G 内存承载上万个按需连接仅占 ~60 MB 内存！

#### 3. 表情包 vs 自由短文字的国内合规与风控边界（非常重要）

| 阶段 | 互动形式 | 合规与风控要求 | 推荐落地时机 |
| :--- | :--- | :--- | :--- |
| **V2（零门槛）** | **官方内置表情包 + 预设快捷短语**<br>（如加油、咖啡、挥手、冲刺、困了、刚上车等） | **零 UGC 风险**：协议只传固定枚举 ID，无需文本审核接口、无需账号登录，可作为首版互动甚至 Pro 表情包扩展 | 紧随 Phase 2/3 上线，体验提升最大、成本最低 |
| **V3（自由文字）** | **用户自由输入简短文字**（≤ 16~20 字，临时气泡 60~120s 自动消失） | **必须补齐四件套**（否则国内应用商店审核易驳回或存在合规风险）：<br>1. **服务端内容安全审核 API**（如阿里云绿网 / 腾讯云天御 TMS，按量约几元/万条，拒绝涉政/广告/辱骂）；<br>2. **单人发送冷却限频**（如 60s 最多 1 条、防刷屏）；<br>3. **举报 & 一键屏蔽此人**（客户端点击气泡即可拉黑该 `clientHash` 并上报）；<br>4. **账号关联溯源**（如未来上国内主流应用商店，配合商业化账号体系一起开放，也可做成 Pro 权益或实名后解锁） | 配合商业化账号体系成熟后上线 |

---

## 6. 与现有 RailFocus 代码库的集成规划

严格遵循项目 Clean Architecture 分层规范（[AGENTS.md](../AGENTS.md)）：

| 层次 | 新增/改动文件 | 职责说明 |
| :--- | :--- | :--- |
| **Domain Model** | `domain/model/sync/PassengerActivity.kt`<br>`domain/model/sync/TrainRoomSnapshot.kt`<br>`domain/model/sync/PassengerDeltaEvent.kt` | 纯 Kotlin 领域模型：标准活动枚举 + `FocusType` 到 `activityCode` 的安全映射函数、车厢快照、上下车变更事件 |
| **Domain Service** | `domain/service/PassengerSyncCoordinator.kt` | `@Singleton` 协调器：监听 `JourneyTimerService` 的 `state` / `progress` / `stationArrival`，统一管理上车、心跳调度、过站换段、防抖、下车与本地 Diff |
| **Data Remote** | `data/remote/sync/PassengerSyncApi.kt`<br>`data/remote/sync/HttpPassengerSyncApi.kt` | 极简 HTTP 客户端接口与实现（复用 `HttpURLConnection` + `kotlinx.serialization.json`，零额外重型依赖） |
| **Data Prefs** | `data/preferences/UserPreferencesRepository.kt` | 新增 `passengerSyncEnabled`（布尔开关，设置页可随时开关）与 `anonymousPassengerId`（本地持久化匿名 UUID） |
| **Service 联动** | `service/FocusTimerService.kt` | 利用 `isAppInForeground` 标志通知 `PassengerSyncCoordinator` 切换前台/后台心跳频率（前台 45s 拉明细 / 后台 90s 仅保活） |
| **UI State & VM** | `ui/focus/FocusSessionUiState.kt`<br>`ui/focus/FocusSessionViewModel.kt` | 增加 `roomSnapshot: TrainRoomSnapshot?`、`stationBoardNotice: String?`；切换 `FocusType` 时调用 `coordinator.onActivityChanged(...)` |
| **UI 组件** | `ui/focus/companion/ActivityVisualRegistry.kt`<br>`ui/focus/companion/CarriageCrowdStage.kt`<br>`ui/focus/companion/PassengerBubbleAvatar.kt`<br>`ui/focus/companion/CompanionOverviewSheet.kt` | 顶部同车人数胶囊、车厢小人+头顶泡泡舞台、点击展开的分布详情抽屉、预留独立动画插槽 |
| **设置页** | `ui/settings/SettingsScreen.kt` | 增加「同车实时同步（匿名共享当前专注分类）」开关，充分尊重隐私与离线偏好 |
| **单元测试** | `app/src/test/java/com/hsr/railfocus/domain/service/PassengerSyncCoordinatorTest.kt`<br>`app/src/test/java/com/hsr/railfocus/domain/model/sync/PassengerActivityMapperTest.kt` | 覆盖 `FocusType` 安全映射、上下车 Diff 算法、网络异常静默降级、退后台降频逻辑 |

---

## 7. 分阶段落地路线图

| 阶段 | 目标与交付物 | 预计工作量 | 费用 |
| :--- | :--- | :--- | :--- |
| **Phase 1：异步同步骨架与 Go 服务端打通** | 1. 编写 Go 纯内存同步服务（`sync-server/`，预留 `bubble` 字段）+ Caddy HTTPS 部署脚本，上线腾讯云 2C2G<br>2. 落地 Android 侧 `PassengerActivity`、`PassengerSyncApi`、`PassengerSyncCoordinator` 及单元测试<br>3. 接入 `FocusSessionViewModel` 与设置页隐私开关 | 2~3 天 | **腾讯云 2C2G 套餐内** |
| **Phase 2：车厢人群气泡 UI 与上下车联动** | 1. 顶部同车人数胶囊 + 过站上下车微提示<br>2. 点击展开的车厢小舞台（代表小人 + 头顶 `PassengerBubble` 对话泡泡 + 分类汇总条）<br>3. 到站同乘纪念统计 | 2~3 天 | **无额外费用** |
| **Phase 3：高频活动独立动画 + 官方表情包** | 1. 落地 `ActivityVisualRegistry`（Compose Canvas 矢量动画）<br>2. 首批上线 **编程、视频、游戏** 3 套独立动画<br>3. 上线 **官方表情包 + 预设快捷语** 轻互动（展开舞台自动提频 / 按需 Go WebSocket） | 3~5 天 | **无额外费用** |
| **Phase 4：自由短文字气泡（商业化成熟期）** | 1. 接入同生态**腾讯云文本内容安全（TMS）**接口<br>2. 增加客户端举报/屏蔽、发送冷却限频、自动过期短文本气泡<br>3. 同一台 2C2G 加轻量 SQLite 即可承接会员/激活码/云同步，无需增购服务器 | 2~3 天 | **极低按量（几元/万条审）** |

---

## 8. 决策定稿汇总与首版服务端蓝图

| 决策项 | 定稿结论 |
| :--- | :--- |
| **冷启动匹配口径** | **分层真实匹配**：L1 同区间优先 → L2 同线路/同发车站 → L3 全国在途（100% 实时，诚实标注口径） |
| **UI 入口与布局** | **默认收起为顶部同车胶囊**（不占地图空间），点击展开车厢人群对话泡泡舞台；纯净模式下自动隐藏 |
| **未来独立动画风格** | **Compose Canvas 极简扁平/几何矢量动画**（跟随 Material 3 动态配色，零图片包体，支持 12~20 FPS 省电节流） |
| **首版后端方案（已定稿）** | **腾讯云轻量应用服务器 2C2G + Go 纯内存单二进制 + Caddy 自动 HTTPS**，绑定专属子域名 `sync.<domain>`。<br>• 若选**大陆节点**（上海/广州/北京）：约 ¥38~99/年、延迟 15~30ms，需在腾讯云做免费 ICP 备案（5~15 工作日，备案期间可用 IP+端口本地联调）；<br>• 若选**中国香港节点**：约 ¥24~34/月、延迟 40~80ms，**免备案当天上线**。 |

### 8.1 腾讯云 2C2G + Go 纯内存服务极简部署蓝图

2C2G 服务器最忌讳堆装 Java/MySQL/Redis 把 2 GB 内存吃满。采用 **Go 单体二进制（纯内存状态）+ Caddy** 是 2C2G 的黄金组合：

- **极致轻量化（连数据库都不用装）**：
  - 所有活跃乘客会话存放在 Go 内存结构体（`sync.RWMutex` + 主表 `map[sessionID]*Session` + 索引 `segmentIndex` / `lineIndex`），1 万并发在线仅占 **< 30 MB 内存**，单次 `sync` 响应 **< 1 ms**；
  - 后台 1 个 goroutine 每 10 秒扫描清理 `expiresAt < now` 的超时会话；
  - 服务器重启零运维风险：因为是临时在线态，乘客 45 秒后下一次心跳会自动把自身重新写回内存，完全无感。
- **3 行 Caddy 配置搞定自动 HTTPS**：
  ```caddyfile
  sync.railfocus.cn {
      reverse_proxy 127.0.0.1:8080
  }
  ```
  Caddy 自动申请并续期 Let's Encrypt TLS 证书，不需要手写 Nginx SSL 配置。
- **内置安全与防刷护栏**：
  - 入口限制请求体 ≤ 2 KB；校验 `activityCode` 白名单；按 `clientHash` / IP 做令牌桶限频（如单客户端每秒 ≤ 2 次，防止脚本刷满人数）；
  - 配合 `systemd` 守护进程（`Restart=always`）+ 腾讯云防火墙仅放行 `80 / 443 / 22` 端口。
- **未来平滑演进（同一台 2C2G 全包）**：
  - V2/V3 加表情包与短文字实时推送：直接在同一个 Go 进程增加 `/v1/presence/ws` 按需 WebSocket，无需加中间件；
  - V3 内容审核：直接内网/同生态调 **腾讯云文本内容安全（TMS）**；
  - 商业化会员/支付/云同步：同机加一个嵌入式 **SQLite（WAL 模式）** 持久化订单与用户状态，2C2G 轻松撑到数万月活！
