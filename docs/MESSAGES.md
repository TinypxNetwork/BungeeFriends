# 消息配置与旧语言功能移除

插件统一使用中文默认消息。首次启动会生成 `plugins/BungeeFriends/messages.yml`，已有文件不会被覆盖。自定义消息缺键或空字符串时回退到内置中文；自定义占位符无效时也回退内置中文，分页标题和悬浮提示采用相同策略。

## 配置与重载

编辑 `messages.yml` 中的消息文字、颜色和占位符，使用 `/friend reload all` 应用；玩家需要原有管理员权限，控制台使用 `/friendconsole reload all`。重载成功提示采用新消息内容。`reload config` 仅重载配置，不更新消息；不再提供 `reload lang` 或其他独立消息重载命令。

消息文件无法解析时，重载失败并保留当前消息，控制台记录原因；首次启动遇到无效文件时使用内置中文。错误文件不会被覆盖。已有调用持有的共享消息实例在成功重载后立即读取新配置。

消息仍支持 `%name%` 等精确占位符、`&` 颜色码、换行、分页按钮和悬浮文本。组合输出可通过 `Message-Order` 调整，详见 [消息顺序说明](message-order.md)。空顺序列表会隐藏整组输出；原有权限过滤和 `hyphen.yml` 控制继续生效。

## 从旧版本升级

- 玩家和控制台的 `lang/language` 子命令、语言补全及帮助已删除。
- `Plugin.Default-Language` 不再生成或生效；已有配置中的旧键保留。
- 旧 `Language/` 文件不会读取、更新或自动导入。需要保留的自定义文案和消息顺序，请人工复制到新的 `messages.yml`；不要复制 `Lang.*`、`Help.Lang`、`Help-Party.Lang`、语言选择顺序或 `Reload.Lang`。
- 旧 YAML 中的 `Player.<uuid>.Language` 字段和已有 MySQL 表中的 `language` 列及其值保留，但不再读写；新玩家不写语言偏好，新建表不含该列。
- 核心 JAR 不再内置旧 `languages/` 资源。消息重载的边框标识为 `FRIEND_RELOAD_MESSAGES` 和 `CONSOLE_RELOAD_MESSAGES`；旧语言选择与语言重载标识不再使用。

## 核心开发接口

核心通过 `Main.getMessageService()` 返回共享的 `MessageService`。调用 `getString`、`format`、`formatException`、`replace`、`getOrder` 或 `getBuiltIn` 读取消息，不需要玩家、UUID 或语言参数。所有文件加载、中文回退和重载发布集中在该模块内，消息读取不访问玩家存储。

旧 `LanguageManager/LanguageUtils`、语言读写方法、控制台语言 UUID 和旧访问入口已移除，直接依赖这些内部类型的扩展需要修改。双端公开 API、DTO、通信协议和插件入口保持兼容。本次尚未实现未来的 i18n 或客户端语言检测。

## 代理端验收

自动测试不启动真实 Bungee 代理，部署后需验证：

- 玩家和控制台帮助不再列出语言选择，Tab 补全不再提供语言候选；原 `lang/language` 参数不能改变消息语言。
- 管理员修改 `Reload.Messages` 后执行 `reload all`，立即看到新提示；`reload config` 不更新消息。无权限玩家仍不能重载。
- 无效 YAML 重载失败后，好友请求、私聊和组队通知继续使用原消息；修正文件后可再次重载。
- 两名玩家互发请求和私聊，检查接收者对应的私人名称/前缀、分页点击、悬浮文本、帮助权限过滤和边框开关。
