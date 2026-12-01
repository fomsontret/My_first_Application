package ru.netology.nmedia.repository

import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ru.netology.nmedia.api.Api
import ru.netology.nmedia.db.AppDb
import ru.netology.nmedia.dto.Post
import ru.netology.nmedia.entity.PostEntity
import java.io.IOException

class PostRepositoryImpl(
    private val db: AppDb
) : PostRepository {

    private val api = Api.service
    private val dao = db.postDao
    private val remoteKeyDao = db.postRemoteKeyDao


    @OptIn(ExperimentalPagingApi::class)
    override val data: Flow<PagingData<Post>> = Pager(
        config = PagingConfig(pageSize = 20),
        remoteMediator = PostRemoteMediator(api, db, dao, remoteKeyDao),
        pagingSourceFactory = dao::pagingSource
    ).flow.map { pagingData ->
        pagingData.map { it.toDto() }
    }

    override suspend fun likeById(id: Long): Post {
        val post = dao.getById(id) ?: throw IOException("Пост не найден")
        dao.likeById(id)
        val response = if (post.likeByMe) api.dislikeById(id) else api.likeById(id)
        return response.body() ?: throw IOException("Сервер вернул пустой ответ")
    }

    override suspend fun removeById(id: Long) {
        val post = dao.getById(id) ?: throw IOException("Пост не найден")
        dao.removeById(id)
        try {
            api.removeById(id)
        } catch (e: Exception) {
            dao.save(post)
            throw e
        }
    }

    override suspend fun save(post: Post) {
        val response = api.save(post)
        if (!response.isSuccessful) {
            throw IOException("Ошибка сохранения: ${response.code()}")
        }
        response.body()?.let {
            dao.save(PostEntity.fromDto(it, visible = true))
        }
    }

    override suspend fun clear() {
        dao.clear()
        remoteKeyDao.removeAll()
    }
}