package info.cafferata.alltrexx

import android.content.Context
import android.graphics.Color
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay

/**
 * Kaartlagen per categorie, gelijk aan iOS en aan de presets op alltrexx.live (KAART_PRESETS):
 * boot = kaart + OpenSeaMap, fiets = CyclOSM + fietsroutes, auto = kaart, vliegtuig = lichte kaart + OpenAIP,
 * persoon = OpenTopoMap + wandelroutes, trein = lichte kaart + OpenRailwayMap. Neerslag (OpenWeatherMap) optioneel.
 */
object Kaartlagen {
    private fun bron(naam: String, maxZoom: Int, template: String, credit: String): OnlineTileSourceBase =
        object : XYTileSource(naam, 0, maxZoom, 256, ".png", arrayOf(""), credit) {
            override fun getTileURLString(index: Long): String = template
                .replace("{z}", MapTileIndex.getZoom(index).toString())
                .replace("{x}", MapTileIndex.getX(index).toString())
                .replace("{y}", MapTileIndex.getY(index).toString())
        }

    private val cartoLicht = bron("CartoLight", 19, "https://a.basemaps.cartocdn.com/light_all/{z}/{x}/{y}.png", "© OpenStreetMap © CARTO")
    private val cyclosm = bron("CyclOSM", 19, "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png", "© OpenStreetMap, CyclOSM")
    private val openTopo = bron("OpenTopoMap", 17, "https://a.tile.opentopomap.org/{z}/{x}/{y}.png", "© OpenStreetMap, OpenTopoMap")
    private val openSeaMap = bron("OpenSeaMap", 18, "https://tiles.openseamap.org/seamark/{z}/{x}/{y}.png", "© OpenSeaMap")
    private val spoor = bron("OpenRailwayMap", 19, "https://a.tiles.openrailwaymap.org/standard/{z}/{x}/{y}.png", "© OpenRailwayMap")
    private fun waymarked(soort: String) = bron("Waymarked-$soort", 18, "https://tile.waymarkedtrails.org/$soort/{z}/{x}/{y}.png", "© Waymarked Trails")
    private fun owm(sleutel: String) = bron("OWM-neerslag", 19,
        "https://tile.openweathermap.org/map/precipitation_new/{z}/{x}/{y}.png?appid=$sleutel", "© OpenWeatherMap")
    private fun openAip(sleutel: String) = bron("OpenAIP", 19,
        "https://api.tiles.openaip.net/api/data/openaip/{z}/{x}/{y}.png?apiKey=$sleutel", "© OpenAIP")

    fun basis(type: TrackerType?): OnlineTileSourceBase = when (type) {
        TrackerType.BIKE -> cyclosm
        TrackerType.PERSON -> openTopo
        TrackerType.PLANE, TrackerType.TRAIN -> cartoLicht
        else -> TileSourceFactory.MAPNIK
    }

    fun extra(type: TrackerType?, openAipSleutel: String?): List<OnlineTileSourceBase> = when (type) {
        TrackerType.BOAT -> listOf(openSeaMap)
        TrackerType.BIKE -> listOf(waymarked("cycling"))
        TrackerType.PERSON -> listOf(waymarked("hiking"))
        TrackerType.TRAIN -> listOf(spoor)
        TrackerType.PLANE -> listOfNotNull(openAipSleutel?.let(::openAip))
        else -> emptyList()
    }

    fun neerslag(sleutel: String) = owm(sleutel)

    /** Transparante laag boven de basiskaart. */
    fun laag(context: Context, kaart: MapView, bron: OnlineTileSourceBase): TilesOverlay =
        TilesOverlay(MapTileProviderBasic(context, bron), context).apply {
            loadingBackgroundColor = Color.TRANSPARENT
            loadingLineColor = Color.TRANSPARENT
            setColorFilter(null)
        }
}
