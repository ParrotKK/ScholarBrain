# ScholarBrain · 糯米学伴

面向课程复习与论文精读的 Android 智能体

糯米学伴支持导入课件和论文、上传代码截图提问、按引用核对原文，并通过日历与闪卡安排复习。课程模式和科研模式分别管理资料与对话。

应用使用 Kotlin、Jetpack Compose 和 Material 3 开发，在手机端管理资料与调度检索，可连接配置好的模型服务，无需单独部署业务后端。

---

## 项目演示

[打开糯米学伴展示网站](https://parrotkk.github.io/ScholarBrain/)

在浏览器中切换课程与科研模式，选择示例问题，查看讲义和论文原页，翻开闪卡自测。网页使用预设问答，无需登录。可按章节观看完整操作视频。

[项目介绍 PPT 和 5 分 27 秒讲解视频](https://github.com/ParrotKK/ScholarBrain/releases/tag/v1.0.0)

视频中，02:05 开始演示导入课件、定位原页和截图排错，03:20 切到科研模式精读论文，04:38 起演示日历、闪卡与会话历史。

## 核心特性

1. **双模式场景引擎（解决「本科课程」与「科研论文」受众冲突）**
   - **课程模式（默认）**：聚焦本科生读课件、背考点闪卡、记作业 DDL；联网兜底默认查询免 Key 的 **中/英文维基百科（Wikipedia API）**；每日早报生成 **「每日备考早报」**（汇总待办 DDL、待复习闪卡与本地课件每日一练），不打扰无关论文信息。
   - **科研模式**：聚焦研究生精读论文、SOTA 对比与组会截稿；顶部切到「科研」后「糯米」会自动戴上圆框学术眼镜，联网与日报无缝切换至 **免 Key arXiv 学术论文 API**，并展开研究方向订阅框生成 **「arXiv 前沿日报」**。
2. **端侧多模态知识库（Knowledge Base）**
   - 直接导入 **PPTX 幻灯片（按页提取正文、演讲备注与内嵌图片）、PDF（含扫描版 PDF 自动识图）、图片截图/拍照、Markdown 与 TXT**。
   - **双引擎图像与图文对识别**：配置视觉模型（如阿里云百炼 `qwen-vl-plus` / 硅基流动 `Qwen2.5-VL`）时走零下载云端 Vision API；未配置时自动无缝降级到本地 **Google ML Kit 中英 CPU OCR**。
   - **BM25 + 向量混合检索**：内置中英双语分词（CJK Unigram + Bigram）与 Okapi BM25，配置 Embedding 模型后自动融合端侧余弦相似度。
3. **Agentic RAG 状态机引擎（Router + Self-RAG 闭环）**
   - **Router 智能路由**：自动决策 `LOCAL_ONLY` / `WEB_ONLY` / `HYBRID` / `DIRECT` 及工具触发意图。
   - **Self-RAG 检索自检（Grader + Query Rewrite）**：对本地召回切片打分（1～5 分），低相关度时自动改写查询词重检，严格限制最大重试次数（1～3 次）防止死循环，超限自动按当前模式降级联网（课程查维基百科 / 科研查 arXiv）或诚实拒答。
   - **原生 Compose Markdown 渲染 & 思考粒子动效**：AI 回复完整支持标题、加粗、高亮引用 `[1]`、列表、引用块、自适应表格与一键复制代码块；生成中展示粒子光晕思考动效与可折叠思考轨迹。
4. **移动端原生工具联动（Human-in-the-Loop）**
   - **翻转复习闪卡**：对话中一键提取 Q&A 闪卡，经人工确认后写入本地 SQLite，支持 3D 翻转背诵、标记掌握及 **导出/分享 Markdown**。
   - **DDL 提取与系统日历写入**：自动提取作业/组会截止日期，确认后写入待办并调用安卓原生 `CalendarContract` 一键写入手机系统日历。
   - **WorkManager 每日早报**：支持后台定时任务与安卓系统通知栏推送。
5. **极简国内主流模型配置**
   - 聚焦 **DeepSeek / 阿里云百炼 / 硅基流动** 3 大主流服务商一键预设；识图模型、路由轻量模型、Embedding、Tavily Key 与自检次数默认收起在 **「高级设置 ⌄」** 折叠卡片中，新手只需填 API Key 即可开用。

---

## 运行环境

- 使用支持 Android Gradle Plugin 9.5.3 的 Android Studio，选择 JDK 25 运行 Gradle。项目自带 Gradle 9.9.3 Wrapper，Java 和 Kotlin 的目标字节码版本为 17。
- 在 SDK Manager 中安装 Android SDK Platform 37、Build-Tools 36.0.0 和 Platform-Tools。应用最低支持 Android 8.0（API 26），目标版本为 API 36。
- 首次构建需要联网下载依赖。应用直接调用配置好的模型服务，无需部署独立业务后端。

## 编译与安装

使用 Android Studio 打开仓库根目录，选择 JDK 25，完成 Gradle 同步后运行 app。也可以在 macOS 的项目根目录执行以下命令。

```bash
# 使用 Android Studio 内置 JDK 运行全部单元测试并编译 Debug APK
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew testDebugUnitTest assembleDebug --no-daemon

# 安装到已连接的安卓真机或模拟器
"$ANDROID_HOME/platform-tools/adb" install -r app/build/outputs/apk/debug/app-debug.apk
```

APK 输出路径：`app/build/outputs/apk/debug/app-debug.apk`

---

## 试用步骤

1. 打开「知识库」，切换课程和科研模式，查看内置资料和原件。浏览资料无需配置模型。
2. 在「设置」的「模型配置」中选择服务商，填写自己账号的 API Key 并选择有访问权限的主模型，保存后再发起问答。提交包未提供密钥。远程服务需要网络，可能产生调用费用。请使用允许发送给服务商的材料。
3. 「高级设置」里可选配识图、路由、自检和 Embedding 模型。识图模型留空时使用本地 OCR，Embedding 模型留空时使用 BM25 关键词检索。要演示向量建库，请先配置可用的 Embedding 模型，再导入资料。
4. 课程模式下，导入一份自己的 PDF 或 PPTX 课件，询问其中一个结论的依据，点开引用对照原页。也可上传错题截图继续追问。检查回答后生成复习卡，在「学习」页翻面自测。
5. 切换科研模式，打开内置的《世界模型》论文，放大图 4，询问记忆模块的作用。也可将 demo_materials 目录下的组会 PPTX 传到设备并导入。回到课程模式，通过历史记录恢复上次对话。

## 实现与验证

界面使用 Kotlin、Jetpack Compose 和 Material 3，SQLite 保存资料与会话。手机端将文档按页分段，保留页码。智能体按问题选择直接回答、本地检索、联网检索或混合查询。证据不足时可改写问题再检索，回答中的引用可用于核查原文。

开发中使用 Codex 辅助排查索引失败并编写回归测试。依据接口限制检查分批逻辑，并用讲义导入流程核对修复效果。针对 text-embedding-v3 和 v4，115 段文本应分为 11 个满批和 1 个尾批。若响应不完整或向量维度不一致，应用丢弃本次不完整的向量结果，仍可用 BM25 检索。相关实现与测试见 DocumentEmbeddings.kt 和 DocumentEmbeddingsTest.kt。

单元测试覆盖分批、解析、排序、日历和接口逻辑。远程服务的实际回答取决于所选模型。后续计划为问题标注正确页码，对比关键词检索与混合检索的前三条结果命中率。
