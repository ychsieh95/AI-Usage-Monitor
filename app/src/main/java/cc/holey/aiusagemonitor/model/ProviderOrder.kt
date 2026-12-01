package cc.holey.aiusagemonitor.model

/** Keeps saved ordering valid when providers are added or preferences contain stale values. */
object ProviderOrder {
    fun normalize(order: List<Provider>): List<Provider> =
        order.distinct() + Provider.entries.filterNot { it in order }

    fun decode(value: String?): List<Provider> = normalize(
        value.orEmpty().split(',').mapNotNull { name ->
            Provider.entries.firstOrNull { it.name == name }
        },
    )

    fun move(order: List<Provider>, provider: Provider, direction: Int): List<Provider> {
        val next = normalize(order).toMutableList()
        val from = next.indexOf(provider)
        val to = (from + direction.coerceIn(-1, 1)).coerceIn(next.indices)
        next.add(to, next.removeAt(from))
        return next
    }
}
