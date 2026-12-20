package dev.parsely.app.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization

/** For names such as "HSBC Credit Card": a keyboard's autocorrect would turn them into words. */
internal val NameKeyboard = KeyboardOptions(
    capitalization = KeyboardCapitalization.Words,
    autoCorrectEnabled = false,
    imeAction = ImeAction.Done,
)

/** For searching sender codes and numbers, which autocorrect would mangle. */
internal val SearchKeyboard = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search)
