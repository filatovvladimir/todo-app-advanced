package com.example.todoapp.homework

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.todoapp.data.database.TodoDatabase
import com.example.todoapp.data.database.dao.TodoDao
import com.example.todoapp.data.database.entity.TodoEntity
import com.example.todoapp.data.api.TodoApiService
import com.example.todoapp.data.network.NetworkManager
import com.example.todoapp.data.repository.CachedTodoRepository
import com.example.todoapp.core.idling.IdlingResourceProvider
import com.example.todoapp.data.database.entity.Priority
import com.example.todoapp.data.database.entity.SyncStatus
import io.mockk.*
import io.qameta.allure.Description
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.annotation.Config


/**
 * Домашнее задание - Часть 1: Тестирование SQLite с in-memory базой данных
 *
 * Цель: Научиться тестировать работу со списком задач используя in-memory Room DB
 * для быстрых и изолированных тестов без файловой системы.
 *
 * ВАЖНО: В этом задании используется настоящая in-memory база данных Room,
 * что позволяет тестировать реальную логику работы с БД без использования файлов.
 */
@RunWith(AndroidJUnit4::class)
@Config(manifest = Config.NONE)
class Task1_SQLiteMockTest {

    private lateinit var database: TodoDatabase
    private lateinit var todoDao: TodoDao
    private lateinit var mockApiService: TodoApiService
    private lateinit var mockNetworkManager: NetworkManager
    private lateinit var mockIdlingResource: IdlingResourceProvider
    private lateinit var repository: CachedTodoRepository
    private lateinit var context: Context

    @Before
    fun setup() {
        // Получаем контекст для тестов
        context = ApplicationProvider.getApplicationContext()

        // Создаем in-memory базу данных Room
        database = Room.inMemoryDatabaseBuilder(
            context,
            TodoDatabase::class.java
        ).build()

        // Получаем DAO из созданной базы данных
        todoDao = database.todoDao()

        // Создаем mock объекты для сетевых компонентов
        mockApiService = mockk()
        mockNetworkManager = mockk()
        mockIdlingResource = mockk()

        every { mockNetworkManager.isNetworkAvailable() } returns false
        every { mockIdlingResource.increment(any()) } just Runs
        every { mockIdlingResource.decrement(any()) } just Runs

        // Создаем репозиторий с реальным DAO и мок-сервисами
        repository = CachedTodoRepository(
            todoDao = todoDao,
            apiService = mockApiService,
            networkManager = mockNetworkManager,
            idlingResource = mockIdlingResource
        )
    }

    @After
    fun tearDown() {
        // Закрываем базу данных после каждого теста
        database.close()
    }

    /**
     * Тест 1: Получение всех задач из in-memory БД
     *
     * Ожидаемый результат:
     * - Вставить 3 задачи в реальную in-memory БД через DAO
     * - Вызвать repository.getAllTodos()
     * - Проверить что все 3 задачи присутствуют в результате
     * - Проверить корректность преобразования Entity в Domain модели
     */
    @Test
    @Description("Тест проверяет корректное получение всех задач из in-memory базы данных")
    fun `test getAllTodos returns all tasks from database`() = runTest {
        val testTodos = listOf(
            TodoEntity(title = "Task 1", description = "Description 1"),
            TodoEntity(title = "Task 2", description = "Description 2"),
            TodoEntity(title = "Task 3", description = "Description 3")
        )

        todoDao.insertTodos(testTodos)


        val result = repository.getAllTodos().first()

        assertEquals(3, result.size)


        val titles = result.map { it.title }
        assertTrue(titles.contains("Task 1"))
        assertTrue(titles.contains("Task 2"))
        assertTrue(titles.contains("Task 3"))

        val descriptions = result.map { it.description }
        assertTrue(descriptions.contains("Description 1"))
        assertTrue(descriptions.contains("Description 2"))
        assertTrue(descriptions.contains("Description 3"))


        result.forEach { todo ->
            assertNotNull(todo.title)
            assertNotNull(todo.id)
        }

    }

    /**
     * Тест 2: Создание новой задачи без интернета
     *
     * Ожидаемый результат:
     * - При отсутствии сети задача сохраняется локально
     * - Статус синхронизации = PENDING
     * - API не вызывается
     */
    @Test
    @Description("Тест проверяет сохранение задачи локально при отсутствии сети")
    fun `test insertTodo saves locally when no network`() = runTest {
        // Arrange
        val newTodo = com.example.todoapp.domain.model.Todo(
            id = 0L,
            title = "New Task",
            description = "New Description",
            isCompleted = false,
            priority = com.example.todoapp.domain.model.TodoPriority.NORMAL,
            syncStatus = com.example.todoapp.domain.model.TodoSyncStatus.LOCAL
        )

        // Настраиваем мок API не вызываться
        coEvery { mockApiService.createTodo(any()) } returns mockk()

        // Act
        repository.insertTodo(newTodo)

        // Assert
        val allTodos = repository.getAllTodos().first()
        assertEquals(1, allTodos.size)
        assertEquals("New Task", allTodos[0].title)
        assertEquals(
            com.example.todoapp.domain.model.TodoSyncStatus.PENDING,
            allTodos[0].syncStatus
        )

        // Проверяем что API не вызывалось (т.к. нет сети)
        coVerify(exactly = 0) { mockApiService.createTodo(any()) }
    }

    /**
     * Тест 3: Поиск задач по ключевому слову
     *
     * Ожидаемый результат:
     * - Mock DAO возвращает задачи содержащие поисковый запрос
     * - Поиск регистронезависимый
     * - Возвращаются только подходящие задачи
     */
    @Test
    @Description("Тест проверяет корректность поиска задач по ключевому слову")
    fun `test searchTodos returns filtered tasks`() = runTest {
        // Arrange
        val testTodos = listOf(
            TodoEntity(title = "Buy groceries", description = "Milk and eggs"),
            TodoEntity(title = "Call John", description = "About meeting"),
            TodoEntity(title = "Email team", description = "Weekly groceries report")
        )

        todoDao.insertTodos(testTodos)

        // Act
        val result = repository.searchTodos("groceries").first()

        // Assert
        assertEquals(2, result.size)
        assertTrue(result.any { it.title.contains("groceries", ignoreCase = true) })
        assertTrue(result.any { it.description?.contains("groceries", ignoreCase = true) == true })

        // Проверяем регистронезависимость
        val upperCaseResult = repository.searchTodos("GROCERIES").first()
        assertEquals(2, upperCaseResult.size)

    }

    /**
     * Тест 4: Обновление статуса задачи (выполнено/не выполнено)
     *
     * Ожидаемый результат:
     * - При вызове toggleCompletion статус меняется
     * - Обновляется время изменения
     * - Статус синхронизации меняется на PENDING
     */
    @Test
    @Description("Тест проверяет изменение статуса выполнения задачи")
    fun `test toggleCompletion changes task status`() = runTest {
        // Arrange

        val testTodo = TodoEntity(
            title = "Test Task",
            description = "Test Description",
            isCompleted = false,
            priority = Priority.NORMAL,
            syncStatus = SyncStatus.SYNCED
        )
        val todoId = todoDao.insertTodo(testTodo)


        // Act
        repository.toggleCompletion(todoId)


        // Assert
        val updatedTodo = todoDao.getTodoById(todoId)
        assertNotNull(updatedTodo)
        // Проверяем, что статус выполнения изменился
        assertTrue(updatedTodo!!.isCompleted)
        // Проверяем, что статус синхронизации стал PENDING
        assertEquals(SyncStatus.PENDING, updatedTodo.syncStatus)
        // Проверяем что время обновления изменилось
        assertTrue(updatedTodo.updatedAt.time >= System.currentTimeMillis() - 1000)

    }

    /**
     * Тест 5: Получение статистики (количество активных/выполненных задач)
     *
     * Ожидаемый результат:
     * - getActiveCount возвращает правильное количество активных задач
     * - getCompletedCount возвращает правильное количество выполненных задач
     */
    @Test
    @Description("Тест проверяет корректность подсчета статистики по задачам")
    fun `test getStatistics returns correct counts`() = runTest {
        // Arrange
        val testTodos = listOf(
            TodoEntity(title = "Active 1", isCompleted = false),
            TodoEntity(title = "Active 2", isCompleted = false),
            TodoEntity(title = "Completed 1", isCompleted = true),
            TodoEntity(title = "Completed 2", isCompleted = true),
            TodoEntity(title = "Completed 3", isCompleted = true)
        )

        todoDao.insertTodos(testTodos)

        // Act & Assert
        val activeCount = repository.getActiveCount().first()
        val completedCount = repository.getCompletedCount().first()

        assertEquals(2, activeCount)
        assertEquals(3, completedCount)

    }

    /**
     * Тест 6: Удаление выполненных задач
     *
     * Ожидаемый результат:
     * - deleteCompletedTodos удаляет только выполненные задачи
     * - Активные задачи остаются в БД
     */
    @Test
    @Description("Тест проверяет удаление только выполненных задач")
    fun `test deleteCompletedTodos removes only completed tasks`() = runTest {
        // Arrange

        val testTodos = listOf(
            TodoEntity(title = "Active 1", isCompleted = false),
            TodoEntity(title = "Active 2", isCompleted = false),
            TodoEntity(title = "Completed 1", isCompleted = true),
            TodoEntity(title = "Completed 2", isCompleted = true)
        )

        todoDao.insertTodos(testTodos)


        // Act
        repository.deleteCompletedTodos()


        // Assert

        val remainingTodos = repository.getAllTodos().first()
        assertEquals(2, remainingTodos.size)
        assertTrue(remainingTodos.all { !it.isCompleted })
        assertTrue(remainingTodos.any { it.title == "Active 1" })
        assertTrue(remainingTodos.any { it.title == "Active 2" })

    }

    /**
     * Тест 7: Фильтрация по приоритету
     *
     * Ожидаемый результат:
     * - getTodosByPriority возвращает только задачи с указанным приоритетом
     */
    @Test
    @Description("Тест проверяет фильтрацию задач по приоритету")
    fun `test getTodosByPriority returns filtered tasks`() = runTest {
        // Arrange
        val testTodos = listOf(
            TodoEntity(title = "High Priority", priority = Priority.HIGH),
            TodoEntity(title = "Normal Priority", priority = Priority.NORMAL),
            TodoEntity(title = "Another High", priority = Priority.HIGH),
            TodoEntity(title = "Low Priority", priority = Priority.LOW)
        )

        todoDao.insertTodos(testTodos)


        // Act

        val highPriorityTodos = repository.getTodosByPriority(
            com.example.todoapp.domain.model.TodoPriority.HIGH
        ).first()


        // Assert
        assertEquals(2, highPriorityTodos.size)
        assertTrue(highPriorityTodos.all { it.priority == com.example.todoapp.domain.model.TodoPriority.HIGH })
        assertTrue(highPriorityTodos.any { it.title == "High Priority" })
        assertTrue(highPriorityTodos.any { it.title == "Another High" })
    }
}