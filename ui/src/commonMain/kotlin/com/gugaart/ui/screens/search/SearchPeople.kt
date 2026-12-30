package com.gugaart.ui.screens.search

import com.gugaart.ui.data.publicOnly
import com.gugaart.ui.data.roomFor
import com.gugaart.ui.data.peopleListed
import androidx.compose.runtime.Immutable
import com.gugaart.ui.data.Person
import com.gugaart.ui.data.Pinyin
import com.gugaart.ui.data.Title
import com.gugaart.ui.data.titleOf
import com.gugugaga.core.EmbyClient
import com.gugugaga.core.ImageUrlOptions
import com.gugugaga.core.ItemsRequestOptions
import com.gugugaga.core.LibraryQuery
import com.gugugaga.core.NamedListOptions
import com.gugaart.ui.search.DocMemo
import com.gugaart.ui.search.SearchIndexStore
import com.gugaart.ui.search.SearchMatch
import com.gugaart.ui.search.SearchQuery









const val PEOPLE_MAX = 6000


@Immutable
data class PersonHit(val person: Person, val range: IntRange?)





suspend fun loadPeopleIndex(client: EmbyClient): List<Person> = SearchIndexStore.get(client).people


suspend fun loadPeopleIndexDirect(client: EmbyClient): List<Person> =
    (if (!client.peopleListed()) emptyList() else client.getPersons(NamedListOptions(limit = PEOPLE_MAX, sortBy = "SortName", sortOrder = "Ascending")).items)
        .filter { !it.name.isNullOrBlank() }
        .map { Person(it.id, it.name.orEmpty(), photo = client.personImage(it.id, it.imageTags["Primary"], ImageUrlOptions(maxWidth = 360))) }


fun searchPeopleLocal(people: List<Person>, query: String, limit: Int = 12): List<PersonHit> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    return SearchMatch.search(DocMemo.people(people), SearchQuery(q), limit).map { PersonHit(it.item, it.range) }
}


fun mergePeople(local: List<PersonHit>, remote: List<Person>, query: String): List<PersonHit> {
    val seen = local.map { it.person.id }.toHashSet()
    return local + remote.filter { seen.add(it.id) }.map { PersonHit(it, SearchMatch.range(it.name, query.trim())) }
}


fun peopleFirst(query: String, titles: List<TitleHit>, people: List<PersonHit>): Boolean {
    val q = query.trim()
    if (q.isEmpty() || Pinyin.isInitialsQuery(q)) return false
    if (titles.any { it.title.name.equals(q, ignoreCase = true) }) return false
    return people.any { it.person.name.equals(q, ignoreCase = true) || (q.length >= 2 && it.person.name.startsWith(q, ignoreCase = true)) }
}


suspend fun loadPersonWorks(client: EmbyClient, personId: String, limit: Int = 40): List<Title> =
    client.publicOnly(
        client.getItems(
            LibraryQuery(personIds = listOf(personId), includeItemTypes = listOf("Movie", "Series"), recursive = true, sortBy = listOf("ProductionYear", "SortName"), sortOrder = "Descending", limit = client.roomFor(limit, limit * 3)),
            ItemsRequestOptions(fields = listOf("PrimaryImageAspectRatio", "Genres", "Overview", "CommunityRating")),
        ).items,
    ).take(limit).map { client.titleOf(it) }
