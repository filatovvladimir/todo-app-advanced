package com.example.todoapp.homework

import com.example.todoapp.data.api.TodoApiService
import com.example.todoapp.data.model.TodoDto
import com.google.gson.Gson
import io.qameta.allure.Description
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Домашнее задание - Часть 2: Тестирование API с MockWebServer
 *
 * Цель: Научиться тестировать сетевые запросы с помощью MockWebServer
 * для проверки корректности работы API без реального сервера.
 */
class Task2_MockWebServerTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var apiService: TodoApiService
    private lateinit var gson: Gson

    @Before
    fun setup() {
        // Инициализируем MockWebServer
        mockWebServer = MockWebServer()
        mockWebServer.start()

        // Создаем Gson для сериализации/десериализации
        gson = Gson()

        // Создаем Retrofit с MockWebServer URL
        val retrofit = Retrofit.Builder()
            .baseUrl(mockWebServer.url("/"))
            .addConverterFactory(GsonConverterFactory.create(gson))
            .client(
                OkHttpClient.Builder()
                    .connectTimeout(5, TimeUnit.SECONDS)
                    .readTimeout(5, TimeUnit.SECONDS)
                    .build()
            )
            .build()

        // Получаем экземпляр TodoApiService
        apiService = retrofit.create(TodoApiService::class.java)
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    @Description("Тестирование успешного получения списка всех задач с сервера")
    fun `test GET all todos returns list of tasks`() = runTest {
        // Создать тестовые данные - список из 3 TodoDto
        val testTodos = listOf(
            TodoDto(
                id = "1",
                title = "Task 1",
                description = "Description 1",
                completed = false,
                priority = "NORMAL",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ),
            TodoDto(
                id = "2",
                title = "Task 2",
                description = "Description 2",
                completed = true,
                priority = "HIGH",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ),
            TodoDto(
                id = "3",
                title = "Task 3",
                description = "Description 3",
                completed = false,
                priority = "LOW",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )

        // Настроить MockWebServer для возврата этих данных
        val mockResponse = MockResponse()
            .setResponseCode(200)
            .setBody(gson.toJson(testTodos))
            .addHeader("Content-Type", "application/json")

        mockWebServer.enqueue(mockResponse)

        // Выполнить запрос через apiService
        val response = apiService.getAllTodos()

        // Проверить полученный результат
        assertTrue("Response should be successful", response.isSuccessful)
        assertEquals(200, response.code())

        val todos = response.body()
        assertNotNull("Response body should not be null", todos)
        assertEquals(3, todos!!.size)

        // Проверить корректность десериализации
        assertEquals("Task 1", todos[0].title)
        assertEquals("Description 2", todos[1].description)
        assertEquals("LOW", todos[2].priority)

        // Проверить что запрос был GET /todos
        val recordedRequest: RecordedRequest? = mockWebServer.takeRequest()
        assertNotNull("Request should be recorded", recordedRequest)
        assertEquals("GET", recordedRequest!!.method)
        assertEquals("/todos", recordedRequest.path)
    }

    @Test
    @Description("Тестирование получения конкретной задачи по идентификатору")
    fun `test GET todo by id returns single task`() = runTest {
        // Создать тестовую задачу с конкретным ID
        val testTodo = TodoDto(
            id = "123",
            title = "Specific Task",
            description = "Specific Description",
            completed = false,
            priority = "HIGH",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        // Настроить ответ сервера
        val mockResponse = MockResponse()
            .setResponseCode(200)
            .setBody(gson.toJson(testTodo))
            .addHeader("Content-Type", "application/json")

        mockWebServer.enqueue(mockResponse)

        // Выполнить запрос по ID
        val response = apiService.getTodoById("123")

        // Проверить полученную задачу
        assertTrue(response.isSuccessful)
        val todo = response.body()
        assertNotNull(todo)
        assertEquals("123", todo!!.id)
        assertEquals("Specific Task", todo.title)
        assertEquals("HIGH", todo.priority)

        // Проверить путь запроса
        val recordedRequest: RecordedRequest? = mockWebServer.takeRequest()
        assertNotNull(recordedRequest)
        assertEquals("/todos/123", recordedRequest!!.path)
    }

    @Test
    @Description("Тестирование создания новой задачи через POST запрос")
    fun `test POST creates new todo and returns it with id`() = runTest {
        // Создать новую задачу без ID
        val newTodo = TodoDto(
            id = null,
            title = "New Task",
            description = "New Description",
            completed = false,
            priority = "NORMAL",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        val createdTodo = newTodo.copy(id = "999") // Сервер присваивает ID

        // Настроить ответ сервера с присвоенным ID
        val mockResponse = MockResponse()
            .setResponseCode(201)
            .setBody(gson.toJson(createdTodo))
            .addHeader("Content-Type", "application/json")

        mockWebServer.enqueue(mockResponse)

        // Выполнить POST запрос
        val response = apiService.createTodo(newTodo)

        // Проверить успешность создания
        assertTrue(response.isSuccessful)
        assertEquals(201, response.code())

        val resultTodo = response.body()
        assertNotNull(resultTodo)
        assertEquals("999", resultTodo!!.id)
        assertEquals("New Task", resultTodo.title)

        // Проверить содержимое запроса и заголовки
        val recordedRequest: RecordedRequest? = mockWebServer.takeRequest()
        assertNotNull(recordedRequest)
        assertEquals("POST", recordedRequest!!.method)
        assertEquals("/todos", recordedRequest.path)
        assertEquals("application/json; charset=UTF-8", recordedRequest.getHeader("Content-Type"))

        // Проверить что в запросе передается правильный JSON
        val requestBody = recordedRequest.body.readUtf8()
        assertTrue(requestBody.contains("New Task"))
        assertTrue(requestBody.contains("New Description"))
    }

    @Test
    @Description("Тестирование обновления существующей задачи через PUT запрос")
    fun `test PUT updates existing todo`() = runTest {
        // Подготовить обновленные данные задачи
        val updatedTodo = TodoDto(
            id = "456",
            title = "Updated Task",
            description = "Updated Description",
            completed = true,
            priority = "HIGH",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis() + 1000
        )

        // Настроить ответ сервера
        val mockResponse = MockResponse()
            .setResponseCode(200)
            .setBody(gson.toJson(updatedTodo))
            .addHeader("Content-Type", "application/json")

        mockWebServer.enqueue(mockResponse)

        // Выполнить обновление
        val response = apiService.updateTodo("456", updatedTodo)

        // Проверить результат
        assertTrue(response.isSuccessful)
        val resultTodo = response.body()
        assertNotNull(resultTodo)
        assertEquals("456", resultTodo!!.id)
        assertEquals("Updated Task", resultTodo.title)
        assertEquals(true, resultTodo.completed)

        // Проверить параметры запроса
        val recordedRequest: RecordedRequest? = mockWebServer.takeRequest()
        assertNotNull(recordedRequest)
        assertEquals("PUT", recordedRequest!!.method)
        assertEquals("/todos/456", recordedRequest.path)

        val requestBody = recordedRequest.body.readUtf8()
        assertTrue(requestBody.contains("Updated Task"))
        assertTrue(requestBody.contains("Updated Description"))
    }

    @Test
    @Description("Тестирование удаления задачи через DELETE запрос")
    fun `test DELETE removes todo`() = runTest {
        // Настроить ответ для удаления - 204 No Content
        val mockResponse = MockResponse()
            .setResponseCode(204)

        mockWebServer.enqueue(mockResponse)

        // Выполнить удаление задачи
        val response = apiService.deleteTodo("789")

        // Проверить код ответа
        assertTrue(response.isSuccessful)
        assertEquals(204, response.code())

        // Проверить что запрос DELETE с правильным путем
        val recordedRequest: RecordedRequest? = mockWebServer.takeRequest()
        assertNotNull(recordedRequest)
        assertEquals("DELETE", recordedRequest!!.method)
        assertEquals("/todos/789", recordedRequest.path)
    }

    @Test
    @Description("Тестирование корректной обработки ошибки 404 Not Found")
    fun `test handles 404 error correctly`() = runTest {
        // Настроить сервер для возврата ошибки 404
        val mockResponse = MockResponse()
            .setResponseCode(404)
            .setBody("""{"error": "Todo not found"}""")

        mockWebServer.enqueue(mockResponse)

        // Выполнить запрос несуществующего ресурса
        val response = apiService.getTodoById("nonexistent")

        // Проверить обработку ошибки
        assertFalse("Response should not be successful for 404", response.isSuccessful)
        assertEquals(404, response.code())
        assertNotNull(response.errorBody())
    }

    @Test
    @Description("Тестирование обработки таймаута запроса")
    fun `test request timeout throws exception`() = runTest {
        // Пересоздаем Retrofit с очень коротким таймаутом
        val shortTimeoutClient = OkHttpClient.Builder()
            .connectTimeout(100, TimeUnit.MILLISECONDS)
            .readTimeout(100, TimeUnit.MILLISECONDS)
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(mockWebServer.url("/"))
            .addConverterFactory(GsonConverterFactory.create(gson))
            .client(shortTimeoutClient)
            .build()

        val shortTimeoutApiService = retrofit.create(TodoApiService::class.java)

        // Настроить сервер с длительной задержкой (больше таймаута)
        val mockResponse = MockResponse()
            .setBodyDelay(500, TimeUnit.MILLISECONDS) // Задержка больше таймаута
            .setBody("""[]""")

        mockWebServer.enqueue(mockResponse)

        // Выполнить запрос и дождаться исключения
        try {
            shortTimeoutApiService.getAllTodos()
            fail("Expected timeout exception but request succeeded")
        } catch (e: Exception) {
            // Ожидаемое исключение - тест проходит
            assertTrue("Expected timeout exception", e is java.net.SocketTimeoutException)
        }
    }

    @Test
    @Description("Тестирование наличия корректных заголовков в запросах")
    fun `test request contains correct headers`() = runTest {
        // Настроить успешный ответ для POST запроса
        val mockResponse = MockResponse()
            .setResponseCode(201)
            .setBody("""{"id": "123", "title": "Test"}""")
            .addHeader("Content-Type", "application/json")

        mockWebServer.enqueue(mockResponse)

        // Выполнить POST запрос (у него точно будет Content-Type)
        val newTodo = TodoDto(
            id = null,
            title = "Test Task",
            description = "Test Description",
            completed = false,
            priority = "NORMAL",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )

        apiService.createTodo(newTodo)

        // Получить информацию об отправленном запросе
        val recordedRequest: RecordedRequest? = mockWebServer.takeRequest()
        assertNotNull(recordedRequest)

        // Проверить наличие необходимых заголовков
        val contentType = recordedRequest!!.getHeader("Content-Type")
        val contentLength = recordedRequest.getHeader("Content-Length")
        val userAgent = recordedRequest.getHeader("User-Agent")
        val host = recordedRequest.getHeader("Host")

        // Для POST запроса Content-Type должен быть обязательно
        assertNotNull("Content-Type header should be present for POST requests", contentType)
        assertTrue("Content-Type should contain application/json",
            contentType!!.contains("application/json"))

        // Content-Length также должен быть для запросов с телом
        assertNotNull("Content-Length header should be present", contentLength)

        // User-Agent обычно добавляется OkHttp
        assertNotNull("User-Agent header should be present", userAgent)

        // Host заголовок должен быть
        assertNotNull("Host header should be present", host)
    }

    @Test
    @Description("Тестирование батчевой синхронизации нескольких задач")
    fun `test batch sync sends multiple todos`() = runTest {
        // Создать несколько задач для синхронизации
        val todosToSync = listOf(
            TodoDto(
                id = null,
                title = "Task 1",
                description = "Desc 1",
                completed = false,
                priority = "NORMAL",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            ),
            TodoDto(
                id = null,
                title = "Task 2",
                description = "Desc 2",
                completed = true,
                priority = "HIGH",
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )

        val syncedTodos = listOf(
            todosToSync[0].copy(id = "100"),
            todosToSync[1].copy(id = "101")
        )

        // Настроить ответ сервера
        val mockResponse = MockResponse()
            .setResponseCode(200)
            .setBody(gson.toJson(syncedTodos))
            .addHeader("Content-Type", "application/json")

        mockWebServer.enqueue(mockResponse)

        // Выполнить batch синхронизацию
        val response = apiService.syncTodos(todosToSync)

        // Проверить результат
        assertTrue(response.isSuccessful)
        val result = response.body()
        assertNotNull(result)
        assertEquals(2, result!!.size)
        assertEquals("100", result[0].id)
        assertEquals("101", result[1].id)

        // Проверить путь и метод запроса
        val recordedRequest: RecordedRequest? = mockWebServer.takeRequest()
        assertNotNull(recordedRequest)
        assertEquals("POST", recordedRequest!!.method)
        assertEquals("/todos/batch", recordedRequest.path)

        val requestBody = recordedRequest.body.readUtf8()
        assertTrue(requestBody.contains("Task 1"))
        assertTrue(requestBody.contains("Task 2"))
    }
}