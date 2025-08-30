package com.ruhidjavadoff.sadmusiqialar.adapter

import android.graphics.drawable.Drawable // RequestListener üçün
import android.view.LayoutInflater
import android.view.ViewGroup
import android.util.Log // Log üçün
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource // RequestListener üçün
import com.bumptech.glide.load.engine.GlideException // RequestListener üçün
import com.bumptech.glide.request.RequestListener // RequestListener üçün
import com.bumptech.glide.request.target.Target // RequestListener üçün
import com.ruhidjavadoff.sadmusiqialar.R
import com.ruhidjavadoff.sadmusiqialar.data.Album
import com.ruhidjavadoff.sadmusiqialar.databinding.ListItemAlbumBinding

class AlbumAdapter(
    private var albums: List<Album>,
    private val onAlbumClick: (Album) -> Unit
) : RecyclerView.Adapter<AlbumAdapter.AlbumViewHolder>() {

    private val TAG = "AlbumAdapter" // Loglama üçün TAG

    inner class AlbumViewHolder(private val binding: ListItemAlbumBinding) : RecyclerView.ViewHolder(binding.root) {

        fun bind(album: Album) {
            binding.txtAlbumItemTitle.text = album.title
            // "Seçilmişlər" albomu üçün artist adını xüsusi mətnlə əvəz edirik
            // Normal albomlar üçün isə album.artistName istifadə olunur

            val isFavoritesAlbum = album.id == -1L // "Seçilmişlər" albomunu ID ilə tanıyırıq

            if (isFavoritesAlbum) {
                binding.txtAlbumItemArtist.text = itemView.context.getString(R.string.favorites_album_description)
                // TODO:drawable qovluğunuzda 'ic_favorites_placeholder.png' adlı bir ikon faylı yaratmalısınız.
                binding.imgAlbumItemArt.setImageResource(R.drawable.ic_favorites_placeholder)
                Log.d(TAG, "Binding Favorites Album: ${album.title}")
            } else {
                binding.txtAlbumItemArtist.text = album.artistName // Normal albomlar üçün ifaçı adı
                Log.d(TAG, "Binding Album: ${album.title}, Art URI: ${album.artUri}")
                Glide.with(itemView.context)
                    .load(album.artUri) // MusicRepository-dən gələn artUri
                    .placeholder(R.drawable.ic_albom)
                    .error(R.drawable.ic_albom)
                    .fallback(R.drawable.ic_albom)
                    .listener(object : RequestListener<Drawable> {
                        override fun onLoadFailed(
                            e: GlideException?,
                            model: Any?,
                            target: Target<Drawable>,
                            isFirstResource: Boolean
                        ): Boolean {
                            Log.e(TAG, "Glide YÜKLƏMƏ UĞURSUZ OLDU (AlbumAdapter): ${album.title}, URI: $model", e)
                            return false // error() və fallback() işləsin
                        }

                        override fun onResourceReady(
                            resource: Drawable,
                            model: Any,
                            target: Target<Drawable>?,
                            dataSource: DataSource,
                            isFirstResource: Boolean
                        ): Boolean {
                            Log.d(TAG, "Glide şəkil uğurla yükləndi (AlbumAdapter): ${album.title}, URI: $model")
                            return false // Glide şəkli normal yerləşdirsin
                        }
                    })
                    .centerCrop()
                    .into(binding.imgAlbumItemArt)
            }

            binding.root.setOnClickListener {
                onAlbumClick(album)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AlbumViewHolder {
        val binding = ListItemAlbumBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return AlbumViewHolder(binding)
    }

    override fun onBindViewHolder(holder: AlbumViewHolder, position: Int) {
        holder.bind(albums[position])
    }

    override fun getItemCount(): Int {
        return albums.size
    }

    fun updateList(newAlbums: List<Album>) {
        albums = newAlbums
        notifyDataSetChanged()
        Log.d(TAG, "AlbumAdapter siyahısı yeniləndi, ${newAlbums.size} element.")
    }
}