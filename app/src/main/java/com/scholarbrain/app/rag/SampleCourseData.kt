package com.scholarbrain.app.rag

import android.content.Context
import com.scholarbrain.app.core.model.AppMode
import com.scholarbrain.app.core.model.ExtractedFlashcardDraft
import com.scholarbrain.app.core.model.ExtractedTodoDraft
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader

object SampleCourseData {

    data class SampleDocSpec(
        val title: String,
        val sourceType: String,
        val content: String
    )

    data class BundledSeedChunk(
        val page: Int,
        val content: String
    )

    data class BundledSeedDoc(
        val id: String,
        val title: String,
        val sourceType: String,
        val appMode: AppMode,
        val pageCount: Int,
        val chunks: List<BundledSeedChunk>,
        val filePath: String? = null
    )

    val LEGACY_PLACEHOLDER_TITLES: Set<String> = setOf(
        "《大模型与智能体系统》第4讲：Agentic RAG 与 Self-RAG.md",
        "《深度学习进阶》第3讲：Transformer 与注意力机制.md",
        "《人工智能应用开发》2026秋季课程大纲与作业DDL.md"
    )

    /**
     * Loads the 26 real pre-extracted Course (计网 + 计组) and Research (World Models) documents
     * bundled in `assets/seed_knowledge.json`.
     */
    fun loadBundledSeedDocuments(context: Context): List<BundledSeedDoc> {
        return runCatching {
            val rawJson = context.assets.open("seed_knowledge.json").use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }
            val root = JSONObject(rawJson)
            val arr = root.getJSONArray("documents")
            val result = mutableListOf<BundledSeedDoc>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val chunkArr = obj.getJSONArray("chunks")
                val chunks = mutableListOf<BundledSeedChunk>()
                for (j in 0 until chunkArr.length()) {
                    val c = chunkArr.getJSONObject(j)
                    chunks.add(
                        BundledSeedChunk(
                            page = c.optInt("page", 1),
                            content = c.optString("content", "")
                        )
                    )
                }
                result.add(
                    BundledSeedDoc(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        sourceType = obj.getString("sourceType"),
                        appMode = AppMode.fromName(obj.optString("mode", "COURSE")),
                        pageCount = obj.optInt("pageCount", 1),
                        chunks = chunks,
                        filePath = obj.optString("filePath", "").ifBlank { null }
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    val courseSeedFlashcards: List<Pair<ExtractedFlashcardDraft, String>> = listOf(
        ExtractedFlashcardDraft(
            question = "数据链路层中，CRC 循环冗余校验能检测所有错误吗？它和可靠传输是什么关系？",
            answer = "CRC 通过生成多项式 G(x) 对帧附加余数 FCS，能检测出所有单比特错、双比特错及长度 ≤ r 的突发错，检错漏检率极低；但 CRC 只做「无差错接受」（丢弃出错帧），不负责重传，可靠传输需配合停止等待 / GBN / SR 等 ARQ 协议或上层 TCP。",
            topic = "计算机网络 · 数据链路层"
        ) to "《计算机网络》第3章：数据链路层",
        ExtractedFlashcardDraft(
            question = "TCP 拥塞控制的四个核心阶段是什么？收到 3 个冗余 ACK 和发生超时有何不同？",
            answer = "四个阶段为：慢开始（cwnd 指数增长）、拥塞避免（达到 ssthresh 后线性 +1 增长）、快重传（连收 3 个冗余 ACK 立即重传）、快恢复（ssthresh=cwnd/2，cwnd 降至新 ssthresh 线性增长）。若发生超时，ssthresh 减半且 cwnd 直接重置为 1 MSS 重新慢开始。",
            topic = "计算机网络 · 传输层"
        ) to "《计算机网络》第6章：传输层（TCP 与 UDP）",
        ExtractedFlashcardDraft(
            question = "Cache 的直接映射、全相联映射与组相联映射各自优缺点是什么？",
            answer = "直接映射硬件最简单、命中快，但冲突失效率高、空间利用率低；全相联映射空间利用率最高、冲突最少，但比较器开销大且慢；组相联映射（如 4 路/8 路）折中两者，主存块映射到固定组内任意行，是现代 CPU 主流方案。",
            topic = "计算机组成原理 · 存储系统"
        ) to "《计算机组成原理》第3章：存储系统与 Cache",
        ExtractedFlashcardDraft(
            question = "水平型微指令与垂直型微指令有何区别？微程序控制器相比硬布线控制器的优势是？",
            answer = "水平型微指令字长较长、并行控制能力强、执行快；垂直型微指令类似机器指令、字短易编但并行性弱。微程序控制器将控制信号存放在控存（CM）中，规整易修改和扩展指令集，而硬布线控制器速度快但电路复杂难改。",
            topic = "计算机组成原理 · CPU"
        ) to "《计算机组成原理》第5章：中央处理器 CPU"
    )

    val researchSeedFlashcards: List<Pair<ExtractedFlashcardDraft, String>> = listOf(
        ExtractedFlashcardDraft(
            question = "World Models (Ha & Schmidhuber, 2018) 的 V-M-C 三模块各自承担什么职责？",
            answer = "V (Vision, VAE) 将高维图像观测压缩为低维隐向量 z；M (Memory, MDN-RNN) 建模环境时序转移概率 P(z_{t+1}|a_t,z_t,h_t) 预测未来；C (Controller) 是极简线性策略，仅在 V+M 生成的「梦境」隐空间中通过 CMA-ES 进化优化。",
            topic = "World Models 奠基"
        ) to "World Models (Ha & Schmidhuber, 2018)",
        ExtractedFlashcardDraft(
            question = "DreamerV3 如何实现一套固定超参数横扫 Minecraft 挖钻石等多样化任务？",
            answer = "基于 RSSM 隐状态世界模型，引入三大鲁棒性技术：Symlog 变换统一不同量级的观测/奖励尺度、Free Bits 防止 KL 坍塌、回报归一化（Percentile Return Normalization）稳定 Actor-Critic 梯度，无需逐任务调参。",
            topic = "DreamerV3"
        ) to "DreamerV3: Mastering Diverse Domains via World Models",
        ExtractedFlashcardDraft(
            question = "Genie (2024) 如何在完全没有动作标注的视频上学习可交互世界模型？",
            answer = "引入无监督隐动作模型（Latent Action Model, LAM），从相邻视频帧中自动推断离散隐动作 Token，并与时空视频 Tokenizer 及 MaskGIT 动力学模型联合训练，实现单张图像即可生成可控可玩的交互环境。",
            topic = "生成式交互世界模型"
        ) to "Genie: Generative Interactive Environments",
        ExtractedFlashcardDraft(
            question = "TD-MPC2 与 DreamerV3 在世界模型架构上最核心的差异是什么？",
            answer = "DreamerV3 需要像素级图像重构解码器并训练在梦境中展开的 Actor-Critic；TD-MPC2 是隐空间（Decoder-free）隐式世界模型，不做图像重构，仅预测隐状态转移与 Q 值，在测试时用 MPPI 在隐空间做实时轨迹规划（MPC）。",
            topic = "隐空间规划世界模型"
        ) to "TD-MPC2: Scalable World Models for Continuous Control"
    )

    val courseSeedTodos: List<ExtractedTodoDraft> = listOf(
        ExtractedTodoDraft(
            title = "计组《微指令与 ALU 实验一》报告整理",
            dueDate = "2026-12-18 23:59",
            course = "计算机组成原理",
            notes = "核对水平型微指令编码位宽与 LDA/LDB 锁存时序"
        ),
        ExtractedTodoDraft(
            title = "计网第 3/5/6 章核心考点刷题与总复习",
            dueDate = "2026-12-23 20:00",
            course = "计算机网络",
            notes = "重点复习 CRC、子网划分、OSPF/BGP 与 TCP 拥塞控制"
        )
    )

    val researchSeedTodos: List<ExtractedTodoDraft> = listOf(
        ExtractedTodoDraft(
            title = "组会精读汇报：DreamerV3 vs TD-MPC2 vs Genie",
            dueDate = "2026-12-19 15:00",
            course = "世界模型组会",
            notes = "对比隐状态 RSSM、Decoder-free MPC 与视频生成式交互仿真"
        ),
        ExtractedTodoDraft(
            title = "具身世界模型综述笔记（GAIA-1 / UniSim / RoboDreamer / IRASim）",
            dueDate = "2026-12-26 22:00",
            course = "文献调研",
            notes = "整理 Real-Robot 交互仿真器的可控性与长程一致性瓶颈"
        )
    )

    // Lightweight inline docs retained for JVM unit tests (no Android AssetManager dependency)
    val sampleDocs: List<SampleDocSpec> = listOf(
        SampleDocSpec(
            title = "《计算机网络》第3章：数据链路层精选.md",
            sourceType = "SAMPLE",
            content = """
# 1. 数据链路层三个基本问题
封装成帧（Framing）、透明传输（字节填充/零比特填充）与差错检测（CRC 循环冗余检验）。
在数据链路层传送的帧中，广泛使用循环冗余检验 CRC 检错技术，在数据后面添加供差错检测用的 n 位冗余码（帧检验序列 FCS）。

# 2. 可靠传输与滑动窗口协议
停止等待协议信道利用率低；连续 ARQ 采用滑动窗口流水线传输。
回退 N 帧（GBN）接收窗口为 1，累计确认，出错后重传后续所有已发送帧；选择重传（SR）接收窗口大于 1，只重传出错分组，需注意窗口大小满足 W_T + W_R <= 2^n。

# 3. 局域网与以太网 MAC 协议
CSMA/CD（载波监听多点接入/碰撞检测）适用于半双工总线以太网，最短有效帧长为 64 字节（512 bit），用于保证在发送完帧前能检测到碰撞。以太网采用二进制指数退避算法计算重传等待时间，冲突次数越多退避窗口呈指数扩大。

# 4. 链路层交换机自学习与 VLAN
以太网交换机工作在数据链路层，通过检查收到帧的源 MAC 地址自动构建并动态更新转发表（自学习算法），并基于目的 MAC 地址精准转发或泛洪广播。虚拟局域网（VLAN, IEEE 802.1Q）在以太网帧中插入 4 字节标签隔离广播域，提升大型校园网安全性与带宽利用率。
            """.trimIndent()
        )
    )
}
