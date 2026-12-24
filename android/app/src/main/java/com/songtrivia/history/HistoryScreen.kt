package com.songtrivia.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.songtrivia.data.db.SongRow
import java.text.DateFormat
import java.util.Date

/** Songs played before, newest first, straight from the phone's store, so it works offline. */
@Composable
fun HistoryScreen(rows: List<SongRow>, onOpen: (String) -> Unit) {
    if (rows.isEmpty()) {
        Text("Songs you play will appear here.", Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge)
        return
    }
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    LazyColumn(Modifier.fillMaxSize()) {
        items(rows, key = { it.key }) { row ->
            Column(
                Modifier.fillMaxWidth().clickable { onOpen(row.key) }.padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text("${row.title} · ${row.artist}", style = MaterialTheme.typography.bodyLarge)
                Text(dateFormat.format(Date(row.lastPlayedAt)), style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
        }
    }
}
