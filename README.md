# 拾卷 · Shijuan

拾卷是一款面向个人书库的 Android 阅读器，适合读财经著作、投资报告和中英文文学。你可以把手机里的文档导入书架，也可以搜索公开资源，下载后离线阅读。读到值得留下的段落时，可以摘录、写笔记，再从笔记跳回原文。

**当前版本 0.6.0** · Android 8.0（API 26）及以上 · 无需拾卷账号或自建服务器

## 开始阅读

1. 在「书架」点击右上角的 **＋**，从系统文件选择器中选择一本或多本文档。拾卷按文件内容去重，改名后再次导入也会识别为同一本书。
2. 打开书籍，在阅读设置里切换左右分页或上下滚动。日间可选米黄、白纸、淡绿三种纸色，应用外观可设为日间、夜间或跟随系统。
3. 在文字版 PDF 中点击 **选字**，拖动选取文字，再选择复制、高亮或批注。阅读纯文本时，长按选中文字后点击 **摘录**。
4. 在「笔记」中搜索书名、摘录或个人想法。点击记录回到对应位置，点击右上角的下载图标将全部笔记和书签导出为 Markdown。

## 格式支持

| 格式 | 阅读方式 | 当前限制 |
| --- | --- | --- |
| PDF | 原页显示、双指缩放、文字选择、高亮、批注 | 选字依赖可提取的文字层。扫描件可查看，暂不支持 OCR |
| EPUB、DOCX | 文字模式支持调节字号和记笔记。点击「图文」可预览图片、标题、列表和表格 | 图文预览采用连续滚动，编辑笔记需切回文字模式。复杂排版可能与原文不同 |
| TXT | 支持 UTF-8、带字节顺序标记的 UTF-16 和 GB18030 | 单个文本文件最大 12 MiB |

单个导入文件最大 256 MiB。EPUB 和 DOCX 的正文解析另有 12 MiB 的解压后大小限制。旧版 `.doc` 和受保护的电子书暂不支持。

## 在线找书

在「找书」输入书名、作者或 HTTPS 文件直链。综合搜索会并行查询多个来源，先返回的结果先显示。也可以选择单一来源，或通过「文学」和「中文搜书」查看精选目录并联网检索。

| 来源 | 适合查找 | 获取方式 |
| --- | --- | --- |
| Open Library、Crossref | 图书版本、出版记录 | 查看来源 |
| Project Gutenberg（通过 Gutendex） | 中英文公版文学 | EPUB |
| Wikimedia Commons | 古籍、扫描文献 | PDF |
| Internet Archive | 开放授权的数字馆藏 | PDF、EPUB 或馆藏页面 |
| arXiv、世界银行 | 学术论文、经济和金融报告 | PDF |

开启 **仅显示免费下载** 可隐藏只有网页入口的结果。文件能否下载取决于源站权限和网络状态。搜索商业著作时，标为「相关资料」的讲义与原书是不同文档。请核对书名、来源和授权后再下载。

## 本地数据与隐私

- 导入时会在应用私有目录创建副本。移出书架会删除该副本，保留外部原件和笔记。重新导入内容相同的文件可恢复笔记关联。
- 阅读进度、书签和批注保存在本机。PDF 批注单独保存，不改写原文件。
- 综合搜索会将关键词发送至多个第三方服务。打开站外入口时，访问和阅读权限由对应平台决定。
- **卸载或清除应用数据前，请保留原件并导出笔记。** Markdown 导出供阅读和整理，不能用于还原整个书库。

## 从源码构建

准备 JDK 17、Android SDK Platform 35 和 Build Tools 34.0.0。设置 `ANDROID_HOME`，或在仓库根目录的 `local.properties` 中设置 `sdk.dir`。项目包含 Gradle 8.9 Wrapper，首次构建需要联网下载依赖。

```sh
git clone https://github.com/RecursiveMarmot/shijuan.git
cd shijuan
```

| 环境 | 运行单元测试并构建调试包 |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat testDebugUnitTest assembleDebug` |
| macOS / Linux | `./gradlew testDebugUnitTest assembleDebug` |

默认输出为 `app/build/outputs/apk/debug/app-debug.apk`。

### Windows 的 D 盘构建配置

若已按本项目的开发环境布局安装工具，可运行 `.\build-local.cmd testDebugUnitTest assembleDebug`。当下表中的 Gradle 启动脚本存在时，`gradlew.bat` 也会自动使用此配置。

| 用途 | 路径 |
| --- | --- |
| SDK | `D:\applicationData\Shijuan\Android\Sdk` |
| Gradle 启动脚本 | `D:\applicationData\Shijuan\Gradle\gradle-8.9\bin\gradle.bat` |
| 依赖缓存 | `D:\applicationData\Shijuan\Gradle\cache` |
| 调试包 | `D:\applicationData\Shijuan\output\app\outputs\apk\debug\app-debug.apk` |

## 代码导览

应用使用 Kotlin、Jetpack Compose 和 Material 3。Room 保存书库与笔记，DataStore 保存偏好，OkHttp 负责检索和下载。

| 目录 | 内容 |
| --- | --- |
| [应用源码](app/src/main/java/com/recursivemarmot/shijuan) | 书架、阅读器、文档解析、笔记和检索来源 |
| [数据库结构](app/schemas) | Room 各版本表结构，用于数据库迁移 |
| [单元测试](app/src/test/java/com/recursivemarmot/shijuan) | 格式识别、图文解析、高亮坐标与搜索结果筛选 |
