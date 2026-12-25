package com.enoch02.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.enoch02.addbook.R
import com.enoch02.resources.LLString

@Composable
internal fun GenreField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val genres = listOf(
        stringResource(LLString.genreAction),
        stringResource(LLString.genreAdventure),
        stringResource(LLString.genreBiography),
        stringResource(LLString.genreChildrens),
        stringResource(LLString.genreClassics),
        stringResource(LLString.genreComedy),
        stringResource(LLString.genreComics),
        stringResource(LLString.genreCrime),
        stringResource(LLString.genreDrama),
        stringResource(LLString.genreFantasy),
        stringResource(LLString.genreHistorical),
        stringResource(LLString.genreHorror),
        stringResource(LLString.genreLiteraryFiction),
        stringResource(LLString.genreManga),
        stringResource(LLString.genreMystery),
        stringResource(LLString.genreNonfiction),
        stringResource(LLString.genreRomance),
        stringResource(LLString.genreScienceFiction),
        stringResource(LLString.genreThriller),
        stringResource(LLString.genreYoungAdult)
    )
    var expanded by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val menuWidth = maxWidth.coerceAtMost(320.dp)

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(stringResource(LLString.genre)) },
            trailingIcon = {
                IconButton(onClick = { expanded = true }) {
                    Icon(
                        painter = painterResource(R.drawable.round_arrow_drop_down_24),
                        contentDescription = stringResource(LLString.genreSuggestionLabel)
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(x = maxWidth - menuWidth, y = 0.dp),
            modifier = Modifier
                .width(menuWidth)
                .heightIn(max = 320.dp)
        ) {
            genres.forEach { genre ->
                DropdownMenuItem(
                    text = { Text(genre) },
                    onClick = {
                        onValueChange(genre)
                        expanded = false
                    }
                )
            }
        }
    }
}
