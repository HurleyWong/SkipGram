package com.hurleywong.skipgram.engine

import com.google.re2j.Pattern

/** Only valid during one scan. No window objects or coordinates in compiled selectors. */
class Node(
    val text: String? = null, val desc: String? = null, val id: String? = null,
    val name: String = "", val clickable: Boolean = false, val visible: Boolean = true,
    val enabled: Boolean = true, val index: Int = 0, val parent: Node? = null,
    val count: Int = 0, val width: Int = 0, val height: Int = 0, val slot: Int = -1
) {
    private var links: MutableList<Node>? = null
    val children: List<Node> get() = links.orEmpty()
    private fun attach(node: Node) {
        val list = links ?: ArrayList<Node>(count.coerceIn(1,32)).also { links=it }
        list.add(node)
    }
    val vid = id?.substringAfterLast('/')
    init { parent?.attach(this) }
    fun attr(key: String): String? = when (key) {
        "text" -> text
        "desc" -> desc
        "name" -> name
        "id" -> id
        "vid" -> vid
        "clickable" -> clickable.toString()
        "visibleToUser" -> visible.toString()
        "enabled" -> enabled.toString()
        "index" -> index.toString()
        "childCount" -> count.toString()
        "width" -> width.toString()
        "height" -> height.toString()
        "text.length" -> text?.length?.toString()
        "desc.length" -> desc?.length?.toString()
        else -> error("未知属性 $key")
    }
}

private typealias Predicate = (Node) -> Boolean
private data class Part(val target: Boolean, val test: Predicate)
private data class Relation(val op: String, val offset: Int) {
    fun from(n: Node): Sequence<Node> = when (op) {
        ">" -> generateSequence(n.parent) { it.parent }.drop(offset - 1).take(1)
        ">n", ">>" -> generateSequence(n.parent) { it.parent }
        "<n" -> n.children.asSequence()
        "<" -> n.children.asSequence().filter { it.index == offset - 1 }
        "<<" -> descendants(n)
        "+", "-" -> n.parent?.children.orEmpty().asSequence().filter {
            it.index == n.index + (if (op == "+") -offset else offset)
        }
        else -> emptySequence()
    }
    private fun descendants(n: Node): Sequence<Node> = sequence {
        for (child in n.children) { yield(child); yieldAll(descendants(child)) }
    }
}

/** Parse the entire expression. Never drop a condition just to obtain a match. */
class Selector(val source: String) {
    private val parts = mutableListOf<Part>()
    private val relations = mutableListOf<Relation>()
    private val target: Int

    init {
        require(source.length in 1..1024)
        val p = Parser(source)
        parts.add(p.part())
        while (!p.done()) {
            require(parts.size < 10)
            relations.add(p.relation())
            parts.add(p.part())
        }
        target = parts.indexOfLast { it.target }.let { if (it < 0) parts.lastIndex else it }
    }

    fun find(nodes: List<Node>): Node? {
        if (parts.size == 1) return nodes.firstOrNull(parts[0].test)
        var budget = 4096
        fun visit(i: Int, n: Node, picked: Node?): Node? {
            require(--budget >= 0) { "超出选择器计算上限" }
            if (!parts[i].test(n)) return null
            val next = if (i == target) n else picked
            if (i == 0) return next
            for (other in relations[i - 1].from(n)) visit(i - 1, other, next)?.let { return it }
            return null
        }
        return nodes.firstNotNullOfOrNull { visit(parts.lastIndex, it, null) }
    }

    private class Parser(val s: String) {
        companion object {
            val sample = Node()
            val ops = listOf("!=","^=","$=","*=","~=","<=",">=","=",">","<")
        }
        var pos = 0
        fun space() { while (s.getOrNull(pos)?.isWhitespace() == true) pos++ }
        fun done(): Boolean { space(); return pos == s.length }
        fun take(t: String): Boolean {
            space()
            if (!s.startsWith(t,pos)) return false
            pos += t.length
            return true
        }
        fun word(): String {
            space()
            val start = pos
            while (pos < s.length && (s[pos].isLetterOrDigit() || s[pos] in "._$")) pos++
            return s.substring(start, pos)
        }
        fun part(): Part {
            val mark = take("@")
            val name = if (take("*")) "*" else word()
            val tests = mutableListOf<Predicate>()
            if (name != "" && name != "*") tests.add { it.name == name || it.name.endsWith(".$name") }
            while (take("[")) {
                tests.add(or(0))
                require(take("]")) { "属性表达式错误" }
            }
            require(name.isNotEmpty() || tests.isNotEmpty()) { "缺少节点条件" }
            return if (tests.size==1) Part(mark,tests[0]) else Part(mark) { n -> tests.all { it(n) } }
        }
        fun relation(): Relation {
            val op = listOf("<<",">>","<",">","+","-").first { take(it) }
            val start = pos
            while (s.getOrNull(pos)?.isDigit() == true) pos++
            val digits = s.substring(start,pos)
            if (digits.isEmpty() && op in listOf("<",">") && s.getOrNull(pos) == 'n') {
                pos++
                return Relation(op+"n",1)
            }
            require(digits.isEmpty() || op.length == 1)
            return Relation(op, if (digits.isEmpty()) 1 else digits.toInt().also { require(it in 1..256) })
        }
        fun or(depth: Int): Predicate {
            require(depth <= 12)
            val list = mutableListOf(and(depth))
            while (take("||")) list.add(and(depth))
            if (list.size == 1) return list.single()
            return { n -> list.any { it(n) } }
        }
        fun and(depth: Int): Predicate {
            val list = mutableListOf(atom(depth))
            while (take("&&")) list.add(atom(depth))
            if (list.size == 1) return list.single()
            return { n -> list.all { it(n) } }
        }
        fun atom(depth: Int): Predicate {
            val negate = take("!")
            if (take("(")) {
                val nested = or(depth+1)
                require(take(")"))
                return { nested(it) != negate }
            }
            require(!negate)
            val key = word()
            sample.attr(key)
            val op = ops.first { take(it) }
            space()
            val quote = s[pos]
            val value = if (quote == '"' || quote == '\'') {
                pos++
                buildString {
                    while (s[pos] != quote) {
                        if (s[pos] == '\\') {
                            pos++
                            if (s[pos] != quote && s[pos] != '\\') append('\\')
                        }
                        append(s[pos++])
                    }
                    pos++
                }
            } else word().also { require(it in listOf("true","false","null") || it.toIntOrNull() != null) }
                .takeUnless { it == "null" }
            if (op in listOf("^=","$=","*=","~=")) require(!value.isNullOrBlank()) { "匹配内容不能为空" }
            val regex = if (op == "~=") Pattern.compile(requireNotNull(value)) else null
            return check@{ n ->
                val a = n.attr(key)
                if (op == "=") return@check a == value
                if (op == "!=") return@check a != value
                if (a == null || value == null) return@check false
                when (op) {
                    "^=" -> a.startsWith(value)
                    "$=" -> a.endsWith(value)
                    "*=" -> a.contains(value)
                    "~=" -> regex!!.matcher(a).matches()
                    else -> {
                        val x = a.toIntOrNull() ?: return@check false
                        val y = value.toIntOrNull() ?: return@check false
                        when (op) { "<" -> x < y; ">" -> x > y; "<=" -> x <= y; else -> x >= y }
                    }
                }
            }
        }
    }
}
