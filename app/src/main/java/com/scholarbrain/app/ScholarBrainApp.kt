package com.scholarbrain.app

import android.app.Application
import com.scholarbrain.app.agent.AgenticRagEngine
import com.scholarbrain.app.agent.WebSearchService
import com.scholarbrain.app.data.local.ScholarBrainDbHelper
import com.scholarbrain.app.data.preferences.SettingsRepository
import com.scholarbrain.app.data.remote.OpenAiCompatibleClient
import com.scholarbrain.app.data.repository.BriefingRepository
import com.scholarbrain.app.data.repository.ChatHistoryRepository
import com.scholarbrain.app.data.repository.KnowledgeRepository
import com.scholarbrain.app.data.repository.StudyRepository
import com.scholarbrain.app.rag.DocumentParser
import com.scholarbrain.app.rag.VisionImageAnalyzer
import com.scholarbrain.app.tools.BriefingGenerator
import com.scholarbrain.app.tools.BriefingNotifier
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class AppContainer(application: Application) {
    val appContext = application.applicationContext
    val dbHelper = ScholarBrainDbHelper(appContext)
    val settingsRepository = SettingsRepository(appContext)
    val llmClient = OpenAiCompatibleClient()
    val visionImageAnalyzer = VisionImageAnalyzer(llmClient)
    val documentParser = DocumentParser(appContext, visionImageAnalyzer)
    val webSearchService = WebSearchService()

    val knowledgeRepository = KnowledgeRepository(appContext, dbHelper, documentParser, llmClient)
    val studyRepository = StudyRepository(dbHelper)
    val briefingRepository = BriefingRepository(dbHelper)
    val chatHistoryRepository = ChatHistoryRepository(dbHelper)

    val agentEngine = AgenticRagEngine(llmClient, knowledgeRepository, webSearchService, visionImageAnalyzer)
    val briefingGenerator = BriefingGenerator(
        context = appContext,
        llmClient = llmClient,
        webSearchService = webSearchService,
        knowledgeRepository = knowledgeRepository,
        studyRepository = studyRepository,
        briefingRepository = briefingRepository
    )
}

class ScholarBrainApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        BriefingNotifier.ensureChannel(applicationContext)
        container = AppContainer(this)
    }
}
