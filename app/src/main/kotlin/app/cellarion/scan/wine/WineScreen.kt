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
import app.cellarion.scan.Doubt
import app.cellarion.scan.R
import app.cellarion.scan.ai.CostOfTheAi
import app.cellarion.scan.ai.FromTheAi
import app.cellarion.scan.openLink
import app.cellarion.scan.ui.BottlePicture
import app.cellarion.scan.ui.LinkButton
import app.cellarion.scan.ui.Page
import app.cellarion.scan.ui.SmallText
import app.cellarion.scan.ui.Title
import app.cellarion.scan.ui.typeAndPlace

/** One wine: what it is, what the member has of it, and the two buttons that keep it. */
@Composable
fun WineScreen(app: AppModel, model: WineModel, doubt: Doubt? = null) {
    val wine = model.wine
    val context = LocalContext.current

    val head = answer(model, app.servers.isOwn, isSure = doubt == null)
    Page(title = wine.name, onBack = app::back, head = head, bottom = { AddBar(app, model) }) {
        Row {
            WhatItIs(wine, Modifier.weight(1f))
            BottlePicture(wine.picture, app.pictures, height = 120.dp, Modifier.padding(start = 16.dp))
        }
        if (doubt != null) OrIsIt(app, doubt)
        YearLine(model.year, model::askYear, isEnabled = model.wish != AddState.Sending)
        if (wine is ShownWine.Known) {
            if (doubt == null) LinkButton(stringResource(R.string.wine_not_this), { app.notThisWine(wine) })
            Spacer(Modifier.height(8.dp))
            ByYear(model.owned, wine.check.rated, model.year)
        } else {
            Spacer(Modifier.height(8.dp))
        }
        wine.fit?.let { YourTaste(it, app.servers.isOwn, onChooseType = app::describeMore) }
        LikeItAtHome(wine.similar)
        model.about?.let { AboutTheWine(it) }
        model.notes?.let { FromTheAi(it, onCorrect = app::describeMore) }
        CostOfTheAi(app.aiUse, Modifier.padding(top = 16.dp))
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
private fun WhatItIs(wine: ShownWine, modifier: Modifier) {
    Column(modifier) {
        Title(wine.name)
        wine.producer?.let {
            Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
        }
        typeAndPlace(wine.type, wine.places)?.let { SmallText(it, Modifier.padding(top = 4.dp)) }
    }
}
