package ru.netology.nmedia.fragment

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.paging.LoadState
import androidx.paging.PagingData
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import ru.netology.nmedia.R
import ru.netology.nmedia.adapter.PostListener
import ru.netology.nmedia.adapter.PostsAdapter
import ru.netology.nmedia.auth.AppAuth
import ru.netology.nmedia.databinding.FragmentFeedBinding
import ru.netology.nmedia.dto.Post
import ru.netology.nmedia.util.StringArg
import ru.netology.nmedia.viewmodel.PostViewModel

class FeedFragment : Fragment() {

    companion object {
        var Bundle.textArg by StringArg
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val binding = FragmentFeedBinding.inflate(inflater, container, false)
        val viewModel: PostViewModel by viewModels()

        binding.signIn.setOnClickListener {
            findNavController().navigate(R.id.action_feedFragment_to_authFragment)
        }

        binding.signOut.setOnClickListener {
            AppAuth.getInstance().removeAuth()
        }

        val adapter = PostsAdapter(
            object : PostListener {
                override fun onLike(post: Post) = viewModel.likeById(post.id)
                override fun onRepost(post: Post) {
                    val intent = Intent().apply {
                        action = Intent.ACTION_SEND
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, post.content)
                    }
                    startActivity(Intent.createChooser(intent, getString(R.string.chooser_share_post)))
                }
                override fun onEdit(post: Post) {
                    viewModel.edit(post)
                    try {
                        findNavController().navigate(
                            R.id.action_feedFragment_to_newPostFragment,
                            Bundle().apply { textArg = post.content }
                        )
                    } catch (e: Exception) {

                    }
                }
                override fun onRemove(post: Post) = viewModel.removeById(post.id)
                override fun onOpenPost(post: Post) {
                    try {
                        findNavController().navigate(
                            R.id.action_feedFragment_to_postFragment,
                            Bundle().apply { textArg = post.id.toString() }
                        )
                    } catch (e: Exception) {
                    }
                }
                override fun onOpenImage(url: String) {
                    try {
                        findNavController().navigate(
                            R.id.action_feedFragment_to_photoFragment,
                            Bundle().apply { putString("url", url) }
                        )
                    } catch (e: Exception) {
                    }
                }
            }
        )

        binding.list.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.data.collectLatest { pagingData: PagingData<Post> ->
                    adapter.submitData(pagingData)
                }
            }
        }

        binding.swipeRefreshLayout.setOnRefreshListener {
            adapter.refresh()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            adapter.loadStateFlow.collect { loadState ->
                binding.swipeRefreshLayout.isRefreshing = loadState.refresh is LoadState.Loading
                binding.progress.isVisible = loadState.refresh is LoadState.Loading && !binding.swipeRefreshLayout.isRefreshing
                binding.errorGroup.isVisible = loadState.refresh is LoadState.Error

                if (loadState.refresh is LoadState.Error) {
                    binding.retry.setOnClickListener { adapter.refresh() }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            AppAuth.getInstance().authStateFlow.collect { authState ->
                val isAuth = authState.id != 0L
                binding.signIn.isVisible = !isAuth
                binding.signOut.isVisible = isAuth
            }
        }

        binding.add.setOnClickListener {
            findNavController().navigate(R.id.action_feedFragment_to_newPostFragment)
        }

        return binding.root
    }
}