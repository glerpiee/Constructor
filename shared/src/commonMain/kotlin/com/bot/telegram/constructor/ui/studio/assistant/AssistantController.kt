package com.bot.telegram.constructor.ui.studio.assistant

import androidx.compose.runtime.*
import com.bot.telegram.constructor.model.BotProject
import com.bot.telegram.constructor.model.PluginDefinition
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.bot.telegram.constructor.platform.currentMillis


data class Review(val entry: ChatMessage, val proposal: ProjectProposal, val base: BotProject?)

@Stable
class AssistantController internal constructor(private val scope: CoroutineScope, private val store: AssistantStorage, val desktop: Boolean,
    private val transport: suspend (ModelProfile, String, ModelInput) -> String = ::sendModelRequest,
) {
    var library by mutableStateOf(AssistantLibrary()); private set
    var chat by mutableStateOf(Conversation()); private set
    var draft by mutableStateOf("")
    var files by mutableStateOf<List<ChatAttachment>>(emptyList()); private set
    private var settingsShown by mutableStateOf(false)
    var addingModel by mutableStateOf(false)
        private set
    var settings: Boolean
        get() = settingsShown
        set(value) {
            if (!value) addingModel = false
            settingsShown = value
        }
    fun addModel() {
        addingModel = true
        settings = true
    }
    var editorPanel by mutableStateOf(false)
        private set
    fun openEditor(project: BotProject, task: AssistantTask) {
        if (disabled && chat.projectId != project.id) {
            notice = "Дождитесь завершения текущего запроса"
            return
        }
        if (chat.projectId != project.id) {
            val recent = library.conversations.firstOrNull { it.projectId == project.id }
            if (recent == null) newChat(task, project) else activate(recent)
        }
        if (chat.task != task) selectTask(task, project.id)
        editorPanel = true
    }
    fun closeEditor() {
        if (!busy) {
            settings = false
            editorPanel = false
            history = false
            review = null
            confirmUndo = false
        }
    }
    var history by mutableStateOf(false)
    var notice by mutableStateOf<String?>(null)
    var review by mutableStateOf<Review?>(null)
    var undo by mutableStateOf<BotProject?>(null)
    var loading by mutableStateOf(true); private set
    var busy by mutableStateOf(false); private set
    var sending by mutableStateOf(false); private set
    var dropped by mutableStateOf(false)
    var confirmUndo by mutableStateOf(false)
    // Transient status banner for recoverable service errors (HTTP 503, timeouts, connection loss).
    var statusBanner by mutableStateOf<String?>(null)
    fun toggleContext() {
        if (!disabled) storeChat(chat.copy(omitHistory = !chat.omitHistory))
    }
    private val drafts = mutableMapOf<String, String>()
    private fun preserveDraft() {
        if (chat.turns.isNotEmpty() && draft.isNotBlank()) drafts[chat.id] = draft else drafts.remove(chat.id)
    }
    private val keys = mutableStateMapOf<String,String>()
    private var request: Job? = null
    private val lock = Mutex()
    private var canWrite = true
    private var revision = 0L
    val profile get() = library.profile
    val locked get() = profile?.let { it.encryptedKey.isNotBlank() && it.id !in keys } == true
    val disabled get() = loading || busy || sending

    suspend fun load() {
        try {
            val result = withContext(Dispatchers.IO) {
                val saved = store.load()
                saved.copy(conversations = saved.conversations.groupBy { it.id }.values.map { versions ->
                    val latest = versions.maxBy { it.modified }
                    latest.copy(turns = latest.turns.distinctBy { it.id })
                })
            }
            library = result
            // Restore device-persisted session keys so a crash or reload never loses the API key.
            result.profiles.forEach { profile ->
                if (profile.encryptedKey.isBlank()) {
                    runCatching { withContext(Dispatchers.IO) { store.loadKey(profile.id) } }
                        .getOrNull()?.takeIf { it.isNotBlank() }?.let { keys[profile.id] = it }
                }
            }
            chat = result.conversations.firstOrNull { it.id == result.current } ?: chat
        } catch (ex: CancellationException) { throw ex }
        catch (_: Exception) { canWrite = false; notice = "Историю не удалось прочитать. Исходный файл сохранён." }
        finally { loading = false }
    }
    private fun update(next: AssistantLibrary) {
        library = next
        if (!canWrite) return
        val version = ++revision
        scope.launch {
            try {
                lock.withLock {
                    if (version == revision) withContext(Dispatchers.IO) { store.save(next) }
                }
            } catch (ex: CancellationException) { throw ex }
            catch (_: Exception) { notice = "Не удалось записать историю на диск" }
        }
    }
    private fun storeChat(current: Conversation) {
        chat = current
        val records = library.conversations.filterNot { it.id == current.id }
        update(library.copy(current = current.id, conversations = if (current.turns.isEmpty()) records else listOf(current) + records))
    }
    fun newChat(task: AssistantTask = AssistantTask.ASK, project: BotProject? = null, initial: String = "") {
        if (disabled) return
        settings = false
        statusBanner = null
        preserveDraft()
        draft = initial; files = emptyList(); notice = null; history = false; review = null
        storeChat(Conversation(task=task,projectId=project?.id,providerId=profile?.id))
    }
    fun activate(conversation: Conversation) {
        if (disabled) return
        settings = false
        if (chat.id == conversation.id) { history=false; return }
        preserveDraft()
        statusBanner = null
        review = null
        chat = conversation; draft = drafts.remove(chat.id).orEmpty(); files = emptyList(); notice = null; history = false
        val modelId = library.profiles.firstOrNull { it.id == conversation.providerId }?.id
        update(library.copy(current = conversation.id, selected = modelId ?: library.selected))
    }
    fun togglePin(id: String) {
        if (disabled) return
        val items = library.conversations.map { if (it.id == id) it.copy(pinned = !it.pinned) else it }
        if (chat.id == id) chat = items.firstOrNull { it.id == id } ?: return
        update(library.copy(conversations = items))
    }
    fun delete(item: Conversation, bound: BotProject? = null) {
        if (disabled) return
        update(library.copy(conversations = library.conversations.filterNot { it.id == item.id }))
        if (chat.id == item.id) newChat(project = bound)
        drafts.remove(item.id)
    }
    fun selectReasoning(value: Reasoning) {
        if (!disabled && chat.reasoning != value) storeChat(chat.copy(reasoning = value))
    }
    fun selectTask(task: AssistantTask, projectId: String? = chat.projectId) {
        if (disabled) return
        val target = if (task == AssistantTask.PYTHON || task == AssistantTask.CPP) null else projectId
        statusBanner = null
        notice = null
        val next = if (target != chat.projectId && chat.turns.isNotEmpty()) Conversation() else chat
        storeChat(next.copy(task = task, projectId = target))
    }
    private fun freshProfileChat() {
        preserveDraft()
        storeChat(Conversation(task = chat.task, projectId = chat.projectId, reasoning = chat.reasoning))
    }
    fun switchProfile(id: String) {
        if (disabled) return
        if (chat.turns.isNotEmpty() && id != chat.providerId) freshProfileChat()
        update(library.copy(selected=id))
        notice = null
    }
    fun removeProfile(id: String) {
        if (disabled) return
        keys.remove(id)
        runCatching { store.removeKey(id) }
        val rest = library.profiles.filterNot { it.id == id }
        update(library.copy(profiles=rest,selected=if (library.selected == id) rest.firstOrNull()?.id else library.selected))
        if (chat.providerId == id) freshProfileChat()
    }
    suspend fun saveProfile(next: ModelProfile, token: String, password: String, keep: Boolean) {
        if (!next.protocol.cli) next.endpoint() else require(desktop)
        require(token.none { it.isISOControl() }) { "Проверьте ключ" }
        val existing = library.profiles.firstOrNull { it.id == next.id }
        val retain = existing != null && existing.baseUrl == next.baseUrl && existing.protocol == next.protocol && token.isBlank() && keep
        val saved = when {
            retain -> next.copy(encryptedKey = existing!!.encryptedKey)
            password.isNotEmpty() && token.isNotBlank() -> withContext(Dispatchers.Default) { next.copy(encryptedKey = ModelKey.seal(token,password,next)) }
            else -> next.copy(encryptedKey = "")
        }
        if (!retain) {
            keys.remove(next.id)
            if (token.isNotBlank()) keys[next.id] = token
            runCatching {
                if (token.isNotBlank()) {
                    if (password.isNotEmpty()) store.removeKey(next.id) else store.saveKey(next.id, token)
                } else {
                    store.removeKey(next.id)
                }
            }
        } else if (token.isNotBlank() && password.isEmpty()) {
            runCatching { store.saveKey(next.id, token) }
        }
        if (chat.turns.isNotEmpty() && (next.id != chat.providerId || existing?.baseUrl != next.baseUrl || existing.protocol != next.protocol)) freshProfileChat()
        update(library.copy(profiles = library.profiles.filterNot { it.id == saved.id } + saved, selected = saved.id))
        notice = null
    }
    suspend fun unlock(password: String) {
        val current = profile ?: return
        keys[current.id] = withContext(Dispatchers.Default) { ModelKey.open(current,password) }
    }
    fun prompt(task: AssistantTask, value: String) {
        update(library.copy(prompts = if (value.isBlank() || value == task.guide) library.prompts - task.name else library.prompts + (task.name to value.trim())))
    }
    fun removeFile(index: Int) { files = files.filterIndexed { i, _ -> i != index } }
    fun attach(read: () -> List<ChatAttachment>) {
        if (disabled) return
        busy = true
        scope.launch {
            try {
                val next = files + withContext(Dispatchers.IO) { read() }
                require(next.size <= ChatFiles.MAX_FILES && next.sumOf { it.bytes.size } <= ChatFiles.TOTAL_LIMIT) { ChatFiles.limitMessage }
                require(next.filter { it.mime == "text/plain" }.sumOf { it.bytes.size } <= ChatFiles.TEXT_LIMIT * 2) { "Выберите меньше исходников" }
                files = next; notice = null
                if (next.isNotEmpty() && chat.task == AssistantTask.ASK && next.any { it.name.endsWith(".zip",true) || it.name.endsWith(".py",true) || it.name.endsWith(".cpp",true) }) selectAfterImport()
            } catch (ex: CancellationException) { throw ex }
            catch (e: Exception) { notice = if (e is IllegalArgumentException) e.message else "Не удалось прочитать вложение" }
            finally { busy = false }
        }
    }
    private fun selectAfterImport() { storeChat(chat.copy(task = AssistantTask.IMPORT)) }
    fun cancel() { request?.cancel() }
    fun send(project: BotProject?, ru: Boolean) {
        if (disabled || draft.isBlank()) return
        val model = profile
        if (model == null || locked) { settings = true; return }
        if (chat.projectId != project?.id) { notice = if (ru) "Проект недоступен. Выберите другой." else "Project unavailable"; return }
        if (chat.providerId != null && chat.providerId != model.id && chat.turns.isNotEmpty()) { notice = "Откройте новый чат для другой модели"; return }
        val key = keys[model.id].orEmpty()
        val secrets = keys.values.toList() + listOfNotNull(project?.botToken) + project?.botAccounts.orEmpty().map { it.botToken }
        val userText = ChatFiles.redact(draft.trim(),secrets)
        val attachments = files
        val source = chat
        val guide = library.prompts[source.task.name]
        val user = ChatMessage(true,userText,attachments.map { it.name }, model.title)
        draft = ""; files = emptyList(); notice = null; sending = true
        storeChat(source.copy(turns=source.turns + user,modified=currentMillis(),providerId=model.id))
        statusBanner = null

        request = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            var restored = true
            try {
                val input = withContext(Dispatchers.Default) { ProjectProposals.input(source.task,guide,project,userText,if (source.omitHistory) emptyList() else source.turns,attachments,secrets) }
                val answer = transport(model, key, input.copy(reasoning = source.reasoning))
                val response = withContext(Dispatchers.Default) {
                    val clean = secrets.filter { it.isNotEmpty() }.fold(answer) { text, secret -> text.replace(secret,"[hidden]") }
                    val raw = ProjectProposals.extract(clean)
                    if (raw == null) ChatMessage(text=ChatFiles.redact(clean),provider=model.title)
                    else {
                        val plan = ProjectProposals.parse(raw,project,source.task)
                        ChatMessage(text=plan.summary, provider=model.title,review=raw,baseRevision=project?.updatedAt)
                    }
                }
                ensureActive()
                statusBanner = null
                storeChat(chat.copy(turns=chat.turns + response,modified=currentMillis()))
                restored = false
            } catch (_: TimeoutCancellationException) { notice = if (ru) "Модель не ответила вовремя" else "Request timed out" }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = when (e) {
                    is ModelServiceUnavailable -> if (ru)
                        "Сервис временно недоступен (HTTP ${e.status}). Черновик и ключ сохранены — нажмите «Отправить» для повтора"
                    else "Service unavailable (HTTP ${e.status}). Draft and key kept — press Send to retry"
                    is ModelTimeout -> if (ru) "Превышено время ожидания ответа. Черновик и ключ сохранены" else "Request timed out. Draft and key kept"
                    is ModelConnectionError -> if (model.protocol.cli) "Проверьте установку CLI и вход в аккаунт" else if (ru) "Нет соединения с сервером. Черновик и ключ сохранены" else "Connection failed. Draft and key kept"
                    is IllegalArgumentException -> ChatFiles.redact(e.message.orEmpty(),secrets).take(200)
                    else -> if (ru) "Проверьте формат ответа и параметры модели" else "Check the response and model settings"
                }
                notice = message
                statusBanner = message
            } finally {
                if (restored && chat.id == source.id) { draft = draft.ifBlank { userText }; files = attachments; storeChat(source) }
                sending = false; request = null
            }
        }
    }
    fun inspect(entry: ChatMessage, base: BotProject?) {
        if (disabled || entry.applied || review != null || confirmUndo) return
        try {
            require(entry.baseRevision == base?.updatedAt) { "Проект изменился. Обновите запрос перед применением." }
            review = Review(entry, ProjectProposals.parse(requireNotNull(entry.review),base,chat.task),base)
        } catch (e: Exception) { notice = e.message?.take(180) }
    }
    fun apply(current: BotProject?, save: suspend (BotProject) -> Unit, install: suspend (PluginDefinition) -> Unit,
              open: (BotProject) -> Unit, installed: () -> Unit) {
        val change = review ?: return
        if (disabled) return
        busy = true
        scope.launch {
            try {
                require(current?.updatedAt == change.entry.baseRevision && current?.id == change.base?.id) { "Проект изменился" }
                val next = change.proposal.project
                if (next != null) {
                    if (current != null) withContext(Dispatchers.IO) { store.backup(current) }
                    save(next)
                    undo = current
                } else install(requireNotNull(change.proposal.plugin))
                storeChat(chat.copy(projectId = next?.id ?: chat.projectId,
                    task = if (next != null) AssistantTask.EDIT else chat.task,
                    turns = chat.turns.map { if (it.id == change.entry.id) it.copy(applied = true) else it }))
                review = null
                if (next != null) open(next) else installed()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { notice = e.message?.take(150) ?: "Не удалось сохранить изменения"; review = null }
            finally { busy = false }
        }
    }
    suspend fun findUndo(project: BotProject?) {
        undo = project?.let { withContext(Dispatchers.IO) { store.previous(it.id) } }
    }
    fun restore(save: suspend (BotProject) -> Unit, open: (BotProject) -> Unit) {
        val item = undo ?: return
        if (disabled) return
        busy = true; confirmUndo = false
        scope.launch {
            try {
                save(item)
                withContext(Dispatchers.IO) { store.clearUndo(item.id) }
                undo = null; open(item)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { notice = "Не удалось восстановить проект" }
            finally { busy = false }
        }
    }
}

