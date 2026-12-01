package ru.netology.nmedia.repository

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import ru.netology.nmedia.api.ApiService
import ru.netology.nmedia.dao.PostDao
import ru.netology.nmedia.dao.PostRemoteKeyDao
import ru.netology.nmedia.db.AppDb
import ru.netology.nmedia.entity.PostEntity
import ru.netology.nmedia.entity.PostRemoteKeyEntity
import ru.netology.nmedia.error.ApiError

@OptIn(ExperimentalPagingApi::class)
class PostRemoteMediator(
    private val service: ApiService,
    private val db: AppDb,
    private val postDao: PostDao,
    private val postRemoteKeyDao: PostRemoteKeyDao,
) : RemoteMediator<Int, PostEntity>() {

    override suspend fun load(
        loadType: LoadType,
        state: PagingState<Int, PostEntity>
    ): MediatorResult {
        try {
            val response = when (loadType) {
                LoadType.REFRESH -> {
                    val maxId = postRemoteKeyDao.max() ?: 0L
                    if (maxId > 0L) {
                        service.getAfter(maxId, state.config.pageSize)
                    } else {

                        service.getLatest(state.config.initialLoadSize)
                    }
                }
                LoadType.PREPEND -> {
                    return MediatorResult.Success(endOfPaginationReached = true)
                }
                LoadType.APPEND -> {
                    val minId = postRemoteKeyDao.min()
                        ?: return MediatorResult.Success(endOfPaginationReached = true)
                    service.getBefore(minId, state.config.pageSize)
                }
            }

            if (!response.isSuccessful) {
                throw ApiError(response.code(), response.message())
            }

            val body = response.body()
                ?: throw ApiError(response.code(), response.message())

            if (body.isEmpty()) {
                return MediatorResult.Success(endOfPaginationReached = loadType != LoadType.REFRESH)
            }

            db.withTransaction {
                if (loadType == LoadType.REFRESH) {
                    postRemoteKeyDao.insert(
                        PostRemoteKeyEntity(
                            type = PostRemoteKeyEntity.KeyType.AFTER,
                            id = body.first().id,
                        )
                    )

                    val maxId = postRemoteKeyDao.max() ?: 0L
                    if (maxId == 0L) {
                        postRemoteKeyDao.insert(
                            PostRemoteKeyEntity(
                                type = PostRemoteKeyEntity.KeyType.BEFORE,
                                id = body.last().id,
                            )
                        )
                    }
                } else if (loadType == LoadType.APPEND) {
                    postRemoteKeyDao.insert(
                        PostRemoteKeyEntity(
                            type = PostRemoteKeyEntity.KeyType.BEFORE,
                            id = body.last().id,
                        )
                    )
                }

                // Вставляем посты (дубликаты обновятся благодаря REPLACE)
                postDao.insert(body.map { PostEntity.fromDto(it, visible = true) })
            }

            return MediatorResult.Success(endOfPaginationReached = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return MediatorResult.Error(e)
        }
    }
}