# BungeeFriends

MySQL 的全部配置现位于主 `config.yml` 的 `MySQL` 节。旧 `mysql.yml` 不再读取，也不会自动导入；升级时请手工复制原来的 8 个配置值，再重启代理。默认 `MySQL.Enable: false`，详见 [存储配置说明](docs/P3_STORAGE.md#mysql-配置)。

Cmd-Sender 自动命令转发及 API 命令代执行已移除。版本保持 3.0.0 / 协议 v2；依赖旧方法的插件需修改并重新编译，旧配置可手工清理，详见 [API 升级说明](docs/API.md#upgrade-after-command-forwarding-removal)。

消息统一使用中文，从 `plugins/BungeeFriends/messages.yml` 读取自定义文案；通过 `/friend reload all` 或控制台 `/friendconsole reload all` 重载。旧 `lang/language` 功能已移除，旧语言文件不会自动导入，详见 [消息配置与升级说明](docs/MESSAGES.md)。

当前 Fork 的迁移进度见 [主计划](docs/MIGRATION_PLAN.md)。双端 API 3.0.0 使用共享类型契约和协议 v2，详情见 [API 使用说明](docs/API.md) 与 [共享模块说明](docs/PROTOCOL_MODULE.md)。构建产物和部署边界见 [Maven 构建说明](docs/P2_BUILD.md)；真实代理/Spigot/MySQL 联调及最终发布验收尚未完成。

某サーバーっぽいフレンドシステム

# スクリーンショット
![40cac0c3318775e8050ac84c54cca0f1](https://i.gyazo.com/40cac0c3318775e8050ac84c54cca0f1.png "40cac0c3318775e8050ac84c54cca0f1")


![03bd2a90ad316fbe87afb9693fa546fd](https://i.gyazo.com/03bd2a90ad316fbe87afb9693fa546fd.png "03bd2a90ad316fbe87afb9693fa546fd")


![f0d350242ec2e3d60e3c9cf34da3f71f](https://i.gyazo.com/f0d350242ec2e3d60e3c9cf34da3f71f.png "0d350242ec2e3d60e3c9cf34da3f71f")

# Open Source Lisence
**・[bStats-Metrics | GNU Lesser General Public License v3.0](https://github.com/Bastian/bStats-Metrics/blob/master/LICENSE)**

**・[LuckPerms | MIT License](https://raw.githubusercontent.com/lucko/LuckPerms/master/LICENSE.txt)**
