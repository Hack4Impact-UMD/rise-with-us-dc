package org.hack4impact.risedc.transit.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.hack4impact.risedc.core.data.transit.PlaceSuggestion
import org.hack4impact.risedc.core.ui.components.RiseButton
import org.hack4impact.risedc.transit.resources.Res
import org.hack4impact.risedc.transit.resources.home_addresses
import org.hack4impact.risedc.transit.resources.home_addresses_credit
import org.hack4impact.risedc.transit.resources.home_addresses_failed
import org.hack4impact.risedc.transit.resources.home_addresses_none
import org.hack4impact.risedc.transit.resources.home_addresses_searching
import org.hack4impact.risedc.transit.resources.home_addresses_unavailable
import org.hack4impact.risedc.transit.resources.home_try_again
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * How the address search is going ("Looking up addresses…", or why there are none), at the top of the list, where
 * it's in view and a screen reader announces it, however many saved places match.
 */
internal fun LazyListScope.addressStatusItem(addresses: AddressSearch, actions: HomeActions) {
    val status = when (addresses) {
        AddressSearch.Idle -> null
        AddressSearch.Searching -> Res.string.home_addresses_searching
        AddressSearch.Failed -> Res.string.home_addresses_failed
        AddressSearch.Unavailable -> Res.string.home_addresses_unavailable
        is AddressSearch.Found -> if (addresses.matches.isEmpty()) Res.string.home_addresses_none else null
    } ?: return
    item(key = "addressStatus") { AddressStatus(status, addresses, actions) }
}

/** OpenStreetMap's matches for the typed text, after the saved places. */
internal fun LazyListScope.addressItems(addresses: AddressSearch, actions: HomeActions) {
    if (addresses !is AddressSearch.Found || addresses.matches.isEmpty()) return
    item(key = "addresses") {
        Column {
            Text(
                stringResource(Res.string.home_addresses),
                modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            // OpenStreetMap's data, via Photon: credited where it's shown.
            Text(
                stringResource(Res.string.home_addresses_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val matches = (addresses as? AddressSearch.Found)?.matches.orEmpty()
    items(matches, key = { "address-${it.id}" }) { match -> AddressRow(match) { actions.onPickAddress(match) } }
}

@Composable
private fun AddressStatus(status: StringResource, addresses: AddressSearch, actions: HomeActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (addresses == AddressSearch.Searching) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            }
            Text(
                stringResource(status),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (addresses == AddressSearch.Failed) {
            RiseButton(stringResource(Res.string.home_try_again), actions.onSearchAddress)
        }
    }
}

/** One address match; shared with Settings' Add Location. */
@Composable
internal fun AddressRow(match: PlaceSuggestion, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        shape = RoundedShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.Center) {
            Text(
                match.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            match.address?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
