# Rail Focus 轻量账号体系与商业化权益底座设计文档

> **文档状态**：已定稿（v1.0）  
> **适用版本**：Rail Focus v3.x+  
> **关联文档**：[ASYNC_PASSENGER_SYNC_DESIGN.md](./ASYNC_PASSENGER_SYNC_DESIGN.md)  
> **已拍板核心决策**：
> - **登录方式**：邮箱 + 密码登录（注册与找回密码通过 6 位邮箱验证码校验）
> - **游客策略**：纯本地专注免登录；开启并查看「同车人数与车厢人群泡泡」必须注册/登录账号（服务端强制 JWT 鉴权，防刷且利于沉淀真实用户与后续商业化）
> - **部署环境**：复用现有腾讯云上海 4核4G3M 服务器 + 单体 Go 服务 + SQLite (WAL)

---

## 1. 设计目标与核心原则

为 Rail Focus 建立一套**低门槛、可扩展、面向未来商业化**的账号底座，同时满足三大需求：

1. **联网身份识别**：区分真实用户与多设备会话，防刷屏/作弊，并为未来 V3 车厢短文字气泡提供合规溯源能力。
2. **商业化收费准备**：提前打通「用户 → 会员等级 / 有效期 / 激活码 / 订单权益」模型，无论前期做买断激活码（如爱发电），还是后期接微信/支付宝正式订阅，表结构与客户端鉴权流程都**无需推翻重做**。
3. **零劝退体验（Guest-First 渐进式登录）**：
   - **绝不强制开屏登录**：未登录用户依然可以完整使用本地番茄钟、地图旅程、手账、里程统计；
   - 登录入口放在 **设置页顶部账号卡** 及 **联网/会员相关触发点**，用户需要联网识别、多端同步或解锁权益时再一键登录。

---

## 2. 登录方式选型（结合中国大陆个人开发者现状）

| 登录方式 | 个人阶段能否开通 | 成本 | 用户体验 | 选型结论 |
| :--- | :--- | :--- | :--- | :--- |
| **邮箱 + 密码（验证码注册 / 找回密码）** | **100% 可以（零营业执照门槛）** | **几乎 0 元**（仅注册与找回密码才发邮件，比每次登录发验证码更省发信量！） | 常规登录秒进无需等邮件，注册/忘记密码用 6 位验证码安全核验，90 天自动续期 | **★★★★★ V1 定稿方案** |
| **手机号短信验证码 / 一键登录** | **个人极难申请**（2025~2026 国内云厂商短信签名普遍强制要求企业/个体户营业执照 + App 备案） | ¥0.045/条 + 易被刷短信接口 | 国内大众最顺手 | **V2 商业化办好个体户/企业执照后再无缝接入** |
| **微信开放平台 App 登录** | **必须企业/个体户主体** + ¥300/年认证费 | ¥300/年 | 国内体验最好 | **V2 商业化阶段接入** |

### 关键架构设计：凭证与账号分离（`users` + `user_identities`）

数据库从第一天起就把 **“用户主体 (`users`)”** 与 **“登录凭证 (`user_identities`)”** 拆成两张表：
- **V1**：用 `provider = "email"`（如 `user@qq.com`）登录；
- **未来 V2**：办好营业执照接上手机号或微信登录后，只需往 `user_identities` 增加 `provider = "phone"` / `"wechat"` 记录，老用户可直接绑定合并，**历史数据、Pro 会员权益与 UID 完全保留不丢失**。

---

## 3. 技术架构与数据存储（零外部数据库运维）

在已有的 **腾讯云 4核4G3M** 上，无需额外购买云 MySQL/Redis：

- **同一 Go 服务进程集成**：在现有 `sync-server` 中新增 `/v1/auth/*` 与 `/v1/account/*` 路由（共用 Caddy HTTPS `sync.railfocus.cn` 或后续新增 `api.railfocus.cn`），内存占用依然控制在 **< 50 MB**。
- **持久化存储：纯 Go SQLite（WAL 模式）**
  - 采用纯 Go 驱动 `modernc.org/sqlite`（`CGO_ENABLED=0`，继续保持 Windows 一键交叉编译出单个 Linux 二进制！）；
  - 开启 `PRAGMA journal_mode=WAL; PRAGMA busy_timeout=5000;`，单机轻松支撑数万注册用户与每秒上千次认证查询；
  - **自动容灾备份**：服务器上配置一个轻量 `cron` 脚本，每天凌晨用 SQLite `.backup` 安全热备一份 `.db` 文件，加密压缩后上传到刚建好的**腾讯云 COS 私有目录**（每月存储费不到 1 分钱）。

---

## 4. 数据库表结构设计（含未来商业化预留）

```sql
-- 1. 用户主表
CREATE TABLE users (
    id              TEXT PRIMARY KEY,              -- UUID v4
    uid             INTEGER UNIQUE NOT NULL,       -- 友好数字编号，如从 10001 起（用于客服/激活码核对）
    nickname        TEXT NOT NULL DEFAULT '',      -- 个人昵称（默认空，仅个人主页可见，V1车厢匿名不公开）
    password_hash   TEXT NOT NULL DEFAULT '',      -- PBKDF2-SHA256 / Argon2id 加盐密码哈希（空表示仅第三方登录）
    avatar_seed     INTEGER NOT NULL DEFAULT 0,    -- 0~15 默认车厢形象种子
    tier            TEXT NOT NULL DEFAULT 'free',  -- 'free' | 'pro'
    pro_expires_at  INTEGER,                       -- Unix 毫秒；NULL 且 tier='pro' 表示永久买断
    status          TEXT NOT NULL DEFAULT 'active',-- 'active' | 'banned'
    created_at      INTEGER NOT NULL,
    updated_at      INTEGER NOT NULL
);

-- 2. 登录凭证表（天然支持邮箱 / 未来手机号 / 微信多端绑定）
CREATE TABLE user_identities (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id         TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider        TEXT NOT NULL,                 -- 'email' | 'phone' | 'wechat'
    identifier      TEXT NOT NULL,                 -- 小写规范化邮箱 / 手机号 / unionId
    verified_at     INTEGER NOT NULL,
    created_at      INTEGER NOT NULL,
    UNIQUE(provider, identifier)
);

-- 3. 邮箱验证码表（短期有效 + 防暴力尝试）
CREATE TABLE otp_codes (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    target          TEXT NOT NULL,                 -- 规范化邮箱
    purpose         TEXT NOT NULL DEFAULT 'login', -- 'login' | 'bind'
    code_hash       TEXT NOT NULL,                 -- SHA-256(code + salt)
    attempts        INTEGER NOT NULL DEFAULT 0,    -- 输错 >= 5 次立即作废
    expires_at      INTEGER NOT NULL,              -- 10 分钟后过期
    used_at         INTEGER,
    created_at      INTEGER NOT NULL
);
CREATE INDEX idx_otp_target ON otp_codes(target, created_at);
CREATE INDEX idx_otp_created_at ON otp_codes(created_at);

-- 4. 长效刷新令牌表（支持多设备管理 & 远程踢下线）
CREATE TABLE refresh_tokens (
    token_hash      TEXT PRIMARY KEY,              -- SHA-256(refresh_token)
    user_id         TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    device_id       TEXT NOT NULL,
    device_name     TEXT NOT NULL DEFAULT '',
    expires_at      INTEGER NOT NULL,              -- 90 天滚动续期
    revoked_at      INTEGER,
    created_at      INTEGER NOT NULL
);
CREATE INDEX idx_rt_user ON refresh_tokens(user_id);

-- 5. 商业化权益 / 激活码表（预留：前期买断激活码，后期也可记录支付订单）
CREATE TABLE redeem_codes (
    code            TEXT PRIMARY KEY,              -- 如 "RF-XXXX-XXXX-XXXX"
    plan            TEXT NOT NULL,                 -- 'pro_30d' | 'pro_365d' | 'pro_lifetime'
    batch_note      TEXT NOT NULL DEFAULT '',      -- 批次备注（如 "爱发电首发"）
    redeemed_by     TEXT REFERENCES users(id),
    redeemed_at     INTEGER,
    created_at      INTEGER NOT NULL
);
```

---

## 5. 认证机制与安全设计（JWT + Refresh Token）

1. **双 Token 机制**：
   - **Access Token（JWT HS256，有效期 2 小时）**：载荷包含 `sub`（`user_id`）、`uid`、`tier`、`exp`。同车同步接口校验 Access Token **零数据库查询**，保持 < 1ms 响应！
   - **Refresh Token（32 字节加密随机数，有效期 90 天）**：服务端只存 SHA-256 哈希；Access Token 过期时客户端静默调用 `/v1/auth/refresh` 换新并滚动续期，用户日常完全无感。
2. **防刷验证码护栏（关键！）**：
   - 同一个邮箱 **60 秒内** 只能发 1 封验证码；
   - 同一个邮箱在滚动 **24 小时** 内最多 **8 封**，注册和重置密码合并计数，已使用或过期的验证码也计入限额。
   - 发码接口按 IP 使用令牌桶限流，容量 5，每 20 秒补充 1 个令牌。
   - 单个验证码 10 分钟有效，输错 **5 次** 立刻失效。
   - 服务启动时及之后每小时清理一次 `otp_codes`，删除创建超过 24 小时的记录。正常运行时记录保留约 24 至 25 小时。
3. **Android 端安全存储**：
   - Token 仅存于应用私有加密存储（Android Keystore + AES-GCM 加密写入 DataStore，不存明文 SharedPreferences，且绝不导出到 `ExportUserDataUseCase` 的本地备份 JSON 中！）。

---

## 6. 核心 API 清单

| 接口 | 方法 | 说明 |
| :--- | :--- | :--- |
| `/v1/auth/email/send-code` | `POST` | 发送 6 位邮箱验证码（`purpose: "register" \| "reset_password"`，带频率限制） |
| `/v1/auth/email/register` | `POST` | 校验邮箱验证码 + 设置密码（≥ 8 位），创建账号并返回 `accessToken`、`refreshToken` 与 `user` |
| `/v1/auth/email/login` | `POST` | 邮箱 + 密码登录（内置登录失败限频防爆破），返回双 Token 与 `user` |
| `/v1/auth/email/reset-password` | `POST` | 校验邮箱验证码 + 设置新密码，同时吊销所有旧设备 `refreshToken` |
| `/v1/auth/refresh` | `POST` | 用 `refreshToken` 静默换取新的 `accessToken` 与滚动 `refreshToken` |
| `/v1/auth/logout` | `POST` | 吊销当前设备的 `refreshToken` |
| `/v1/account/me` | `GET` | 拉取当前最新用户信息、会员等级 `tier` 与 `proExpiresAt` |
| `/v1/account/profile` | `PATCH` | 更新昵称、`avatarSeed` 等基础资料 |
| `/v1/account/delete` | `DELETE` | 校验密码后，在同一事务内删除绑定邮箱的所有验证码记录、账号、身份绑定和刷新令牌。任一步失败则回滚。 |
| `/v1/account/redeem` | `POST` | *(V2 商业化预留)* 核销 Pro 激活码并立即刷新 `tier` |

---

## 7. 与「异步同车同步系统」的无缝融合

在 [ASYNC_PASSENGER_SYNC_DESIGN.md](./ASYNC_PASSENGER_SYNC_DESIGN.md) 的 `/v1/presence/sync` 接口上只需加一条规则：

- **请求头支持可选 `Authorization: Bearer <accessToken>`**：
  - **已登录用户**：服务端解析 JWT 拿到 `userId` 和 `tier`，用 `u:<userId>` 作为内部身份键（天然跨设备去重、服务端可识别会员等级、未来可解锁 Pro 专属车厢动画/表情包、以及 V3 短文字合规溯源），**对外返回给其他乘客的 `peers` 依然完全匿名（不暴露邮箱或真实 ID）**。
  - **未登录游客（策略可选）**：
    - **选项 A（推荐）**：允许游客使用 `clientHash` 体验基础同车人数与人群泡泡，登录账号后解锁自定义形象、未来互动表情包/短文字与多端权益；
    - **选项 B**：必须登录账号后才能开启「同车实时同步」（纯本地专注仍无需登录）。

---

## 8. 邮件发信服务准备（0 元起步）

等 `railfocus.cn` 备案通过（或现在即可验证 DNS TXT 记录），推荐使用：
- **腾讯云邮件推送 SES** 或 **阿里云邮件推送 DirectMail**（国内收发 QQ 邮箱 / 163 邮箱送达率最高，不会被轻易归进垃圾箱；阿里云 DirectMail 每天送 **200 封免费额度**，腾讯云 SES 也有免费体验包且超额仅 ~¥0.002/封）；
- 发件地址：`noreply@mail.railfocus.cn`（只需在腾讯云 DNS 加几条 TXT/MX 验证记录，5 分钟配好）；
- **开发调试期**：Go 服务端支持 `MAIL_MODE=console`（不真发邮件，直接把 6 位验证码打印在服务端日志里，本地和联调零门槛秒测！）。

---

## 9. 分阶段实施顺序建议

1. **阶段 A（服务端账号模块 + 同车融合）**：在 `sync-server` 内集成纯 Go SQLite + `auth` 模块（邮箱验证码登录、JWT/RefreshToken、注销接口、`sync` 可选鉴权）+ 完整单元测试，部署到腾讯云服务器。
2. **阶段 B（Android 账号 + 同车同步核心）**：落地加密 Token 存储、设置页账号登录卡片、邮箱验证码登录页、`PassengerSyncCoordinator` 自动携带 Token。
3. **阶段 C（车厢人群气泡 UI）**：顶部同车人数胶囊 + 点击展开车厢人群与头顶对话泡泡舞台。
4. **阶段 D（商业化接入）**：配好邮件推送发信域名，按需开启激活码核销（`redeem_codes`）或后期企业主体下的微信/支付宝订阅。
