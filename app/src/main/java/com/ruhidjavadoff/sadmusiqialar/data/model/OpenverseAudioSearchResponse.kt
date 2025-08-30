package com.ruhidjavadoff.sadmusiqialar.data.model // Paket adını öz layihənizə uyğunlaşdırın

import com.google.gson.annotations.SerializedName

data class OpenverseAudioSearchResponse(
    @SerializedName("result_count")
    val resultCount: Int,
    @SerializedName("page_count")
    val pageCount: Int,
    @SerializedName("page_size")
    val pageSize: Int,
    @SerializedName("page")
    val page: Int,
    @SerializedName("results")
    val results: List<AudioResult>
)

data class AudioResult(
    @SerializedName("id")
    val id: String,
    @SerializedName("title")
    val title: String?,
    @SerializedName("creator")
    val creator: String?,
    @SerializedName("creator_url")
    val creatorUrl: String?,
    @SerializedName("url")
    val audioUrl: String?,
    @SerializedName("thumbnail")
    val thumbnailUrl: String?,
    @SerializedName("license")
    val license: String?, // Məsələn: "by-sa" (API-dən gələn format)
    @SerializedName("license_version")
    val licenseVersion: String?,
    @SerializedName("license_url")
    val licenseUrl: String?,
    @SerializedName("foreign_landing_url")
    val foreignLandingUrl: String?,
    @SerializedName("duration")
    val duration: Int?,
    @SerializedName("filetype")
    val filetype: String?,
    @SerializedName("source")
    val source: String?,
    @SerializedName("category")
    val category: String?,
    @SerializedName("tags")
    val tags: List<AudioTag>?
)

data class AudioTag(
    @SerializedName("name")
    val name: String?
)
