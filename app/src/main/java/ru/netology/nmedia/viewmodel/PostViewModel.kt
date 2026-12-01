package ru.netology.nmedia.viewmodel

import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import ru.netology.nmedia.auth.AppAuth
import ru.netology.nmedia.db.AppDb
import ru.netology.nmedia.dto.Post
import ru.netology.nmedia.repository.PostRepository
import ru.netology.nmedia.repository.PostRepositoryImpl

private val empty = Post(
    id = 0, content = "", author = "", likedByMe = false,
    likes = 0, published = "", video = "", reposts = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class PostViewModel(application: android.app.Application) : AndroidViewModel(application) {

    private val repository: PostRepository = PostRepositoryImpl(AppDb.getInstance(application))

    private val cached: Flow<PagingData<Post>> = repository.data.cachedIn(viewModelScope)


    val data: Flow<PagingData<Post>> = AppAuth.getInstance().authStateFlow
        .flatMapLatest { _ -> cached }

    val edited = MutableLiveData(empty)
    private val _postCreated = MutableLiveData<Boolean>()
    val postCreated: LiveData<Boolean> get() = _postCreated
    private val _error = MutableLiveData<Boolean>()
    val error: LiveData<Boolean> get() = _error

    init {

        viewModelScope.launch {
            AppAuth.getInstance().authStateFlow.collect {
                repository.clear()
            }
        }
    }

    fun likeById(id: Long) {
        viewModelScope.launch {
            try { repository.likeById(id) } catch (e: Exception) { _error.value = true }
        }
    }

    fun removeById(id: Long) {
        viewModelScope.launch {
            try { repository.removeById(id) } catch (e: Exception) { _error.value = true }
        }
    }

    fun save(content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        val currentPost = edited.value ?: return
        viewModelScope.launch {
            try {
                repository.save(currentPost.copy(content = trimmed))
                edited.value = empty
                _postCreated.value = true
            } catch (e: Exception) { _error.value = true }
        }
    }

    fun edit(post: Post) { edited.value = post }

    fun changeContent(content: String) {
        val text = content.trim()
        if (edited.value?.content == text) return
        edited.value = edited.value?.copy(content = text)
    }
}

