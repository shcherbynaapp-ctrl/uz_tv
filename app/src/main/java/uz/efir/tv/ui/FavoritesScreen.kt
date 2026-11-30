package uz.efir.tv.ui

import uz.efir.tv.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.efir.tv.EfirApp

@Composable
fun FavoritesScreen(actions: ChannelActions, modifier: Modifier = Modifier, openChannels: () -> Unit) {
    val repo = EfirApp.repo
    val visible by repo.visible.collectAsStateWithLifecycle()
    val favorites by repo.prefs.favorites.collectAsStateWithLifecycle()
    val epg by repo.epg.collectAsStateWithLifecycle()
    val now = rememberNow()
    var editing by rememberSaveable { mutableStateOf(false) }

    val byId = remember(visible) { visible.associateBy { it.channel.id } }
    val items = remember(byId, favorites) { favorites.mapNotNull { byId[it] } }
    val hidden = favorites.size - items.size
    val ids = remember(items) { items.map { it.channel.id } }

    LazyVerticalGrid(
        columns = if (editing) GridCells.Fixed(1) else GridCells.Adaptive(160.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (editing) 8.dp else 12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.padding(top = 16.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Sevimlilar", "Избранное"), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        when {
                            editing -> tr("Tartibni strelkalar bilan oʻzgartiring", "Измените порядок стрелками")
                            hidden > 0 -> tr("Yana $hidden tasi hozir ishlamayapti va yashirilgan", "Ещё $hidden сейчас не работают и скрыты")
                            else -> tr("Menyuni ochish uchun kanalni bosib turing", "Удерживайте канал, чтобы открыть меню")
                        },
                        color = EfirColors.Muted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (items.size > 1) FilterPill(if (editing) tr("Tayyor", "Готово") else tr("Tartib", "Порядок"), editing) { editing = !editing }
            }
        }
        if (items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(tr("Hozircha boʻsh", "Здесь пока пусто"), tr("Bu yerga qoʻshish uchun kanal yonidagi ♡ ni bosing yoki kartasini bosib turing.", "Нажмите ♡ возле канала или удерживайте его карточку, чтобы добавить сюда.")) {
                    Button(
                        onClick = openChannels,
                        colors = ButtonDefaults.buttonColors(containerColor = EfirColors.Yellow, contentColor = EfirColors.OnYellow),
                    ) { Text(tr("Kanallarga", "К каналам")) }
                }
            }
        }
        itemsIndexed(items, key = { _, it -> it.channel.id }) { index, item ->
            if (editing) {
                Row(
                    Modifier.fillMaxWidth().animateItem().clip(RoundedCornerShape(16.dp)).background(EfirColors.Card).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LogoTile(item.channel, size = 48.dp, corner = 12.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(item.channel.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    // Індекси в повному списку улюблених (з прихованими).
                    val from = favorites.indexOf(item.channel.id)
                    IconButton(onClick = { repo.prefs.moveFavorite(from, from - 1) }, enabled = index > 0, modifier = Modifier.focusRing()) {
                        Icon(Icons.Filled.KeyboardArrowUp, tr("Yuqoriga", "Вверх"))
                    }
                    IconButton(onClick = { repo.prefs.moveFavorite(from, from + 1) }, enabled = index < items.lastIndex, modifier = Modifier.focusRing()) {
                        Icon(Icons.Filled.KeyboardArrowDown, tr("Pastga", "Вниз"))
                    }
                    IconButton(onClick = { repo.prefs.toggleFavorite(item.channel.id) }, modifier = Modifier.focusRing()) {
                        Icon(Icons.Outlined.Delete, tr("Olib tashlash", "Убрать"), tint = EfirColors.Muted)
                    }
                }
            } else {
                GridCard(
                    item, epg, now,
                    onClick = { actions.play(item.channel.id, ids) },
                    onLongClick = { actions.menu(item.channel) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}
