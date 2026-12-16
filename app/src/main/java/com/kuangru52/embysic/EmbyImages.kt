package com.kuangru52.embysic

/**
 * Builds Emby image URLs.
 *
 * Emby reports the primary image in three different ways:
 *  - `ImageTags["Primary"]`      - the item owns the image (albums, artists);
 *  - `PrimaryImageItemId/Tag`    - the image is inherited (folders, collection folders), and
 *                                  `ImageTags` is usually `{}` in that case;
 *  - `AlbumPrimaryImageTag`      - a song without its own image, inheriting from its album.
 *
 * A single guess is not enough: libraries that keep the cover as `folder.jpg` expose an empty
 * MusicAlbum item, so the album id 404s while the parent folder id renders fine. [primaryImageCandidates]
 * returns the whole ordered list and the caller tries them one by one.
 */
fun EmbyItem.primaryImageCandidates(serverUrl: String, accessToken: String, maxWidth: Int = 600): List<String> {
    if (serverUrl.isBlank()) return emptyList()
    val base = serverUrl.trimEnd('/')

    fun url(id: String, tag: String?): String =
        "$base/emby/Items/$id/Images/Primary?MaxWidth=$maxWidth&api_key=$accessToken" +
            if (tag.isNullOrEmpty()) "" else "&tag=$tag"

    val candidates = LinkedHashSet<String>()

    // 1. 条目自己就有图，最可信
    val ownTag = ImageTags?.get("Primary")
    if (!ownTag.isNullOrEmpty() && !Id.isNullOrEmpty()) {
        candidates.add(url(Id, ownTag))
        candidates.add(url(Id, null)) // tag 过期时无 tag 的地址通常还能出图
    }

    // 2. 服务端标注的继承图（文件夹、合集）
    if (!PrimaryImageItemId.isNullOrEmpty()) {
        candidates.add(url(PrimaryImageItemId!!, PrimaryImageTag))
    }

    // 3. 专辑图：先带 tag，再不带 tag（有些库 tag 变了但图还在）
    if (!AlbumId.isNullOrEmpty()) {
        candidates.add(url(AlbumId!!, AlbumPrimaryImageTag))
        if (!AlbumPrimaryImageTag.isNullOrEmpty()) candidates.add(url(AlbumId!!, null))
    }

    // 4. 父文件夹（封面存成 folder.jpg 的库，真正能出图的往往是这一张）
    if (!ParentId.isNullOrEmpty()) {
        candidates.add(url(ParentId!!, null))
    }

    // 5. 什么都没有时最后试一次条目自身，由服务端自己做向上继承
    if (candidates.isEmpty() && !Id.isNullOrEmpty()) {
        candidates.add(url(Id, null))
    }

    return candidates.toList()
}

fun EmbyItem.primaryImageUrl(serverUrl: String, accessToken: String, maxWidth: Int = 600): String? =
    primaryImageCandidates(serverUrl, accessToken, maxWidth).firstOrNull()

/**
 * 条目在 Emby 上是否真的挂了图。
 *
 * 不能拿 [primaryImageUrl] 判空：它对没有图的曲目也会拼出候选地址（父文件夹之类），
 * 判假等于永远相信「服务端有图」，那网易云兜底就再也不会被触发。
 */
fun EmbyItem.hasPrimaryImage(): Boolean =
    ImageTags?.get("Primary") != null ||
        !PrimaryImageItemId.isNullOrEmpty() ||
        !AlbumPrimaryImageTag.isNullOrEmpty()
