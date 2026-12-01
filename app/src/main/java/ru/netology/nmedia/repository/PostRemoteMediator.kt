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
            val maxId = postRemoteKeyDao.max()
            val minId = postRemoteKeyDao.min()
            val wasEmpty = maxId == null

            val response = when (loadType) {
                LoadType.REFRESH ->
                    if (maxId != null) service.getAfter(maxId, state.config.pageSize)
                    else service.getLatest(state.config.initialLoadSize)

                LoadType.PREPEND ->
                    maxId?.let { service.getAfter(it, state.config.pageSize) }
                        ?: return MediatorResult.Success(endOfPaginationReached = true)

                LoadType.APPEND ->
                    minId?.let { service.getBefore(it, state.config.pageSize) }
                        ?: return MediatorResult.Success(endOfPaginationReached = true)
            }

            if (!response.isSuccessful) {
                throw ApiError(response.code(), response.message())
            }
            val body = response.body()
                ?: throw ApiError(response.code(), response.message())

            if (body.isEmpty()) {
                return MediatorResult.Success(endOfPaginationReached = true)
            }

            db.withTransaction {
                when (loadType) {
                    LoadType.REFRESH -> {
                        postRemoteKeyDao.insert(
                            PostRemoteKeyEntity(
                                PostRemoteKeyEntity.KeyType.AFTER,
                                body.maxOf { it.id }
                            )
                        )
                        if (wasEmpty) {
                            postRemoteKeyDao.insert(
                                PostRemoteKeyEntity(
                                    PostRemoteKeyEntity.KeyType.BEFORE,
                                    body.minOf { it.id }
                                )
                            )
                        }
                    }
                    LoadType.PREPEND -> postRemoteKeyDao.insert(
                        PostRemoteKeyEntity(
                            PostRemoteKeyEntity.KeyType.AFTER,
                            body.maxOf { it.id }
                        )
                    )
                    LoadType.APPEND -> postRemoteKeyDao.insert(
                        PostRemoteKeyEntity(
                            PostRemoteKeyEntity.KeyType.BEFORE,
                            body.minOf { it.id }
                        )
                    )
                }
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