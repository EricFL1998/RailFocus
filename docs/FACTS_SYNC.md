# 趣味知识同步

管理员通过独立的 `sync-server` 仓库发布差量，Android 通过公开的只读接口更新知识库。全程无需登录，不上传个人解锁记录。内置内容继续来自 `app/src/main/assets/city_facts.json`。

## 发布与修订

在服务端仓库创建 UTF-8 文件 `updates.json`。下面的内容只用于本机联调。

```json
{
  "items": [
    {
      "factKey": "nanjing-rail-001",
      "city": "南京",
      "category": "railway",
      "title": "铁路",
      "content": "这里填写已经核实的知识正文。",
      "replacesBundled": false
    }
  ]
}
```

- 新增时分配唯一的 `factKey`，以后修订沿用原键并提交完整字段。重复发布相同内容不会增加版本号。撤回可单独提交 `{"deleteKeys":["nanjing-rail-001"]}`。
- 城市为空时作为通用备选。默认合并云端与内置知识，同一城市按正文去重。一条有效的 `replacesBundled: true` 就会隐藏该城市全部内置知识，撤掉最后一个标记后恢复。
- 护照和到站卡可接收修订。已解锁的云端知识按到访城市和稳定键识别。升级时若本地还留有修订前的云端缓存，会据此给旧的「城市|正文」记录补键。
- 更多分类、长度和鉴权规则见服务端仓库的 `README.md`。管理员密钥只在发布工具中使用。

## 本机联调

在独立的开发环境中，进入服务端仓库运行以下 PowerShell 命令。使用新的数据库目录，避免混用线上密钥或数据。

```powershell
$env:LISTEN_ADDR = "127.0.0.1:19382"
$env:DB_PATH = "./data/facts-dev/railfocus.db"
go run ./cmd/server
```

另开终端进入同一仓库。默认只校验，传入 `-apply` 后向本地服务发布。以下命令假设服务进程没有设置 `ADMIN_KEY`，会在数据库旁自动生成密钥文件。

```powershell
go run ./cmd/facts -file updates.json
go run ./cmd/facts -file updates.json -url http://127.0.0.1:19382 -key-file ./data/facts-dev/admin.key -apply
Invoke-RestMethod http://127.0.0.1:19382/v1/facts/version
```

在 Android 仓库用以下命令安装调试包。示例假设只连接了一台测试模拟器。调试端口会切换该构建的整个同步服务地址，包括账号与同车接口。正式包的地址不受影响。

```powershell
adb reverse tcp:19382 tcp:19382
.\gradlew.bat :app:assembleDebug -PincludeEmulatorAbi=true -PdebugSyncPort=19382
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

1. 进入首页，等待自动检查。在「我的 → 设置 → 趣味知识」核对缓存条数与上次检查时间，条数只包含有效的云端记录。
2. 使用同一个键修改正文并重新发布。点「立即同步」应显示成功，再次检查应显示「已是最新」。
3. 停止本地服务后同步，确认旧内容仍可读。重启服务并发布撤回记录，点「重新同步」核对缓存条数。
4. 测完执行 `adb reverse --remove tcp:19382`，重新构建默认调试包时去掉 `-PdebugSyncPort`。

## 缓存和恢复规则

- 首页启动或重新可见时检查。完整同步成功后 6 小时内跳过自动请求，手动操作随时可用。失败不会推进最后成功时间。
- 每次从 `/v1/facts/changes` 按 `nextSince` 续传，每页最多 500 条，单次最多 20 页。还有更新时允许立即继续，后续自动检查也会续传。仅在完整同步后复用末页的 `ETag`。
- 缓存文件 `files/cloud_facts_overlay.json` 以原子替换方式保存条目、版本和库标识。网络异常、响应不完整或写入失败时保留原缓存。
- 识别到 `datasetId` 改变或服务端版本倒退时从头拉取。换库过程超过 20 页会暂存进度，整库拉取完成后再切换。旧版服务不提供库标识时仍支持增量同步。
