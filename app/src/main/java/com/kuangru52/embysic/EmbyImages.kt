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
 * The old code only checked `ImageTags`, so inherited covers fell through to a wrong item id and
 * either rendered a stranger's artwork or 404'd.
 */
fun EmbyItem.primaryImageUrl(serverUrl: String, accessToken: String, maxWidth: Int = 600): String? {
    if (serverUrl.isBlank()) return null

    val imageId: String
    var tag: String? = null

    when {
        ImageTags?.get("Primary") != null -> {
            imageId = Id
            tag = ImageTags?.get("Primary")
        }

        !PrimaryImageItemId.isNullOrEmpty() -> {
            imageId = PrimaryImageItemId!!
            tag = PrimaryImageTag
        }

        // 只有当专辑确实带了封面 tag 才走专辑；某些库（封面存成文件夹 folder.jpg）会给一个
        // 空的 MusicAlbum 条目，按专辑 id 取图必然 404，反而把后面能用的父文件夹挡住。
        !AlbumId.isNullOrEmpty() && !AlbumPrimaryImageTag.isNullOrEmpty() -> {
            imageId = AlbumId!!
            tag = AlbumPrimaryImageTag
        }

        !ParentId.isNullOrEmpty() -> imageId = ParentId!!

        else -> return null
    }

    val tagQuery = if (tag.isNullOrEmpty()) "" else "&tag=$tag"
    return "${serverUrl.trimEnd('/')}/emby/Items/$imageId/Images/Primary" +
        "?MaxWidth=$maxWidth&api_key=$accessToken$tagQuery"
}

/**
 * 条目在 Emby 上是否真的挂了图。
 *
 * 不能拿 [primaryImageUrl] 判空：它对没有图的曲目也会退到 `ParentId` 拼一个地址出来，
 * 拼出来的那个 URL 十有八九是 404，会让「要不要去网上补封面」永远判成「有图」。
 */
fun EmbyItem.hasPrimaryImage(): Boolean =
    ImageTags?.get("Primary") != null ||
        !PrimaryImageItemId.isNullOrEmpty() ||
        !AlbumPrimaryImageTag.isNullOrEmpty()