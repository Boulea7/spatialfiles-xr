package io.github.boulea7.spatialfiles.core.browse

import io.github.boulea7.spatialfiles.core.model.FileEntry
import io.github.boulea7.spatialfiles.core.model.FileSort
import io.github.boulea7.spatialfiles.core.model.Page
import io.github.boulea7.spatialfiles.core.model.SortDirection

/**
 * 文件名即时过滤（SPEC F2.2：搜索为文件名即时过滤；中文按子串直接匹配）。
 * 大小写不敏感；空查询不过滤。
 */
object FileFilter {
    fun matches(query: String, entry: FileEntry): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        return entry.name.contains(q, ignoreCase = true)
    }

    fun filter(entries: List<FileEntry>, query: String): List<FileEntry> =
        entries.filter { matches(query, it) }
}

/**
 * 排序规则：目录优先 → 所选字段（名称按小写、时间/大小按数值）→ id 全序兜底。
 * 比较器是全序的，分页追加与重算结果稳定。
 */
object FileSorter {
    fun comparator(sort: FileSort): Comparator<FileEntry> {
        val directoriesFirst = compareByDescending<FileEntry> { it.isDirectory }
        val fieldComparator: Comparator<FileEntry> = when (sort.field) {
            io.github.boulea7.spatialfiles.core.model.SortField.NAME ->
                compareBy { it.name.lowercase() }
            io.github.boulea7.spatialfiles.core.model.SortField.MODIFIED_TIME ->
                compareBy { it.modifiedEpochMs }
            io.github.boulea7.spatialfiles.core.model.SortField.SIZE ->
                compareBy { it.sizeBytes }
        }
        val orderedField = if (sort.direction == SortDirection.ASC) {
            fieldComparator
        } else {
            fieldComparator.reversed()
        }
        return directoriesFirst.then(orderedField).thenBy { it.id }
    }

    fun sort(entries: List<FileEntry>, sort: FileSort): List<FileEntry> =
        entries.sortedWith(comparator(sort))
}

/** 浏览查询参数（搜索词 + 排序 + 页大小），[normalized] 负责钳制与 trim。 */
data class FileQuery(
    val search: String = "",
    val sort: FileSort = FileSort.DEFAULT,
    val pageSize: Int = DEFAULT_PAGE_SIZE,
) {
    fun normalized(): FileQuery = copy(
        search = search.trim(),
        pageSize = pageSize.coerceIn(1, MAX_PAGE_SIZE),
    )

    companion object {
        const val DEFAULT_PAGE_SIZE: Int = 100

        /** SPEC §4.1-4：每页 ≤ 200。 */
        const val MAX_PAGE_SIZE: Int = 200
    }
}

/** 过滤 + 排序的纯函数入口（列表即时重算）。 */
object BrowseRules {
    fun apply(entries: List<FileEntry>, query: FileQuery): List<FileEntry> {
        val normalized = query.normalized()
        return FileSorter.sort(FileFilter.filter(entries, normalized.search), normalized.sort)
    }
}

/**
 * 分页累积器：把 DocumentFile/SAF 分页（每页 ≤200）或 SMB 分页结果按稳定 key
 * 合并，跨页重复条目只保留首次出现的一份，保证「分页无重复无遗漏」（§12）。
 *
 * 注意：过滤/排序在 [BrowseRules.apply] 中对 [items] 全量重算；累积器只负责
 * 去重与保序追加。
 */
class PageAccumulator<T>(private val keyOf: (T) -> String) {
    private val byKey = LinkedHashMap<String, T>()

    val items: List<T> get() = byKey.values.toList()

    val size: Int get() = byKey.size

    fun reset() {
        byKey.clear()
    }

    /** 追加一页；返回本页中实际新增的条目（重复 key 被丢弃）。 */
    fun append(page: Page<T>): List<T> = appendAll(page.items)

    fun appendAll(items: List<T>): List<T> {
        val added = ArrayList<T>()
        for (item in items) {
            val key = keyOf(item)
            if (!byKey.containsKey(key)) {
                byKey[key] = item
                added += item
            }
        }
        return added
    }
}

/** 面包屑节点（id 用于去重/返回栈，path 为源内路径）。 */
data class Crumb(
    val id: String,
    val name: String,
    val path: String,
)

/**
 * 目录返回栈 + 面包屑状态机（SPEC F2.1：面包屑与目录返回栈同步）。
 * W1 是唯一导航根；下钻 [enter] 压栈，[back] 弹栈，[jumpTo] 截断到指定层级。
 */
class DirectoryNavigation(initial: Crumb = ROOT_CRUMB) {
    private val stack: MutableList<Crumb> = mutableListOf(initial)

    val breadcrumbs: List<Crumb> get() = stack.toList()

    val current: Crumb get() = stack.last()

    val canBack: Boolean get() = stack.size > 1

    /** 下钻到子目录；与当前节点同 id 时忽略（幂等）。返回是否压栈。 */
    fun enter(crumb: Crumb): Boolean {
        if (crumb.id == current.id) return false
        stack.add(crumb)
        return true
    }

    /** 返回上一级；已在根时返回 null（调用方据此退出 W1 根页）。 */
    fun back(): Crumb? {
        if (stack.size <= 1) return null
        stack.removeAt(stack.lastIndex)
        return current
    }

    /** 跳转到面包屑第 [index] 层（0 为根），截断其后的栈；越界返回 null。 */
    fun jumpTo(index: Int): Crumb? {
        if (index < 0 || index >= stack.size) return null
        while (stack.size > index + 1) stack.removeAt(stack.lastIndex)
        return current
    }

    val depth: Int get() = stack.size - 1

    companion object {
        val ROOT_CRUMB: Crumb = Crumb(id = "root", name = "文件", path = "")
    }
}
