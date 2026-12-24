package app.cellarion.scan.wine

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.cellarion.scan.AppModel
import app.cellarion.scan.R
import app.cellarion.scan.openLink
import app.cellarion.scan.ui.BottlePicture
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.Title
import app.cellarion.scan.ui.typeAndPlace

/** One wine: what it is, what the member has of it, and the two buttons that keep it. */
@Composable
fun WineScreen(app: AppModel, model: WineModel) {
    val wine = model.wine
    val context = LocalContext.current

    Page(title = wine.name, onBack = app::back, bottom = { AddBar(app, model) }) {
        Row {
            WhatItIs(wine, app.servers.isOwn, Modifier.weight(1f))
            BottlePicture(wine.picture, app.pictures, height = 120.dp, Modifier.padding(start = 16.dp))
        }
        YearLine(model.year, model::askYear, isEnabled = model.wish != AddState.Sending)
        if (wine is ShownWine.Known) {
            LinkButton(stringResource(R.string.wine_not_this), { app.notThisWine(wine) })
            wine.check.wished?.let { if (it.onWishlist) OnWishlist(it.vintages) }
            model.owned?.let { AtHome(it, model.year) }
            wine.check.rated?.let { Ratings(it, model.year) }
        }
        wine.fit?.let { YourTaste(it, app.servers.isOwn, onChooseType = app::describeMore) }
        model.telling?.let { TellCellarion(app, it) }
        (wine as? ShownWine.Known)?.check?.page?.let { page ->
            Spacer(Modifier.height(8.dp))
            LinkButton(stringResource(R.string.wine_open), { context.openLink(page) }, icon = R.drawable.open)
        }
    }

    model.sheet?.let { sheet ->
        val website = app.servers.current.server.address
        AddBottleSheet(sheet, wine.name, model.year, website, model::askYear, model::closeSheet)
    }
    if (model.isAskingYear) YearSheet(model.year, model::changeYear, model::closeYear)
}

@Composable
private fun WhatItIs(wine: ShownWine, isOwnServer: Boolean, modifier: Modifier) {
    Column(modifier) {
        Title(wine.name)
        wine.producer?.let {
            Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
        }
        typeAndPlace(wine.type, wine.places)?.let {
            Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
        }
        if (wine is ShownWine.New) {
            Text(
                stringResource(if (isOwnServer) R.string.wine_new_own else R.string.wine_new),
                Modifier.padding(top = 12.dp),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
