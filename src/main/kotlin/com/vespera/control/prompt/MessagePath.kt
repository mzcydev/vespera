package com.vespera.control.prompt

import com.vespera.control.model.Message

/** Walks the message tree by parentId links. */
object MessagePath {
	/** Path from the root message down to [leaf], in order. */
	fun pathTo(all: List<Message>, leaf: Message): List<Message> {
		val byId = all.associateBy { it.id }
		val path = ArrayDeque<Message>()
		var current: Message? = leaf
		val seen = HashSet<String>()
		while (current != null) {
			val id = current.id
			if (id != null && !seen.add(id)) break
			path.addFirst(current)
			current = current.parentId?.let { byId[it] }
		}
		return path.toList()
	}

	/** Path to the newest message in [all], which is the active branch. */
	fun activePath(all: List<Message>): List<Message> {
		val leaf = all.lastOrNull() ?: return emptyList()
		return pathTo(all, leaf)
	}
}
