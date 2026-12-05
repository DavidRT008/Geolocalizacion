package com.example.mapas;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class OpenStreetMapActivity extends AppCompatActivity {

    private static final int REQUEST_LOCATION_PERMISSION = 1001;

    private MapView map = null;
    private MyLocationNewOverlay myLocationOverlay;
    private final ExecutorService executorService = Executors.newSingleThreadExecutor();

    // Servidor de OpenStreetMap Francia (100% gratuito, libre y sin necesidad de API Key)
    public static final OnlineTileSourceBase OSM_FRANCE = new XYTileSource(
            "OSM-France",
            0, 19, 256, ".png",
            new String[]{
                    "https://a.tile.openstreetmap.fr/osmfr/",
                    "https://b.tile.openstreetmap.fr/osmfr/",
                    "https://c.tile.openstreetmap.fr/osmfr/"
            }
    );

    // Servidor CartoDB Light
    public static final OnlineTileSourceBase CARTO_LIGHT = new XYTileSource(
            "CartoDB-Light",
            0, 19, 256, ".png",
            new String[]{
                    "https://a.basemaps.cartocdn.com/light_all/",
                    "https://b.basemaps.cartocdn.com/light_all/",
                    "https://c.basemaps.cartocdn.com/light_all/"
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Configuración de osmdroid
        Configuration.getInstance().setUserAgentValue("MapasApp_Bolivia_v1.0");
        Configuration.getInstance().load(getApplicationContext(),
                getSharedPreferences("osmdroid", MODE_PRIVATE));

        setContentView(R.layout.activity_open_street_map);

        map = findViewById(R.id.map);

        // Usar la fuente de mapas pública de OpenStreetMap Francia por defecto
        map.setTileSource(OSM_FRANCE);

        // Habilitar controles de zoom táctil
        map.setMultiTouchControls(true);

        // Definir ubicación inicial (Santa Cruz de la Sierra, Bolivia)
        GeoPoint santaCruzPoint = new GeoPoint(-17.7833, -63.1821);
        map.getController().setZoom(15.0);
        map.getController().setCenter(santaCruzPoint);

        // 1. Configurar MyLocationNewOverlay con GpsMyLocationProvider
        setupMyLocationOverlay();

        // 2. Configurar barra de búsqueda (Search Bar)
        setupSearchBar();

        // 3. Configurar FAB para centrar mi ubicación
        FloatingActionButton fabMyLocation = findViewById(R.id.fab_my_location);
        fabMyLocation.setOnClickListener(v -> centerOnUserLocation());

        // 4. Configurar FAB para cambiar capas del mapa (Layer Switcher)
        FloatingActionButton fabLayerSwitch = findViewById(R.id.fab_layer_switch);
        fabLayerSwitch.setOnClickListener(v -> showLayerPopupMenu(fabLayerSwitch));

        // Solicitar permisos de ubicación
        checkAndRequestLocationPermissions();
    }

    private void setupMyLocationOverlay() {
        GpsMyLocationProvider provider = new GpsMyLocationProvider(this);
        myLocationOverlay = new MyLocationNewOverlay(provider, map);
        myLocationOverlay.enableMyLocation();
        map.getOverlays().add(myLocationOverlay);
    }

    private void setupSearchBar() {
        EditText etSearch = findViewById(R.id.et_search);
        ImageButton btnSearch = findViewById(R.id.btn_search);

        btnSearch.setOnClickListener(v -> performSearch(etSearch.getText().toString().trim()));

        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch(etSearch.getText().toString().trim());
                return true;
            }
            return false;
        });
    }

    private void performSearch(String query) {
        if (query.isEmpty()) {
            Toast.makeText(this, "Ingrese una dirección o lugar a buscar", Toast.LENGTH_SHORT).show();
            return;
        }

        executorService.execute(() -> {
            Geocoder geocoder = new Geocoder(OpenStreetMapActivity.this, Locale.getDefault());
            try {
                List<Address> addresses = geocoder.getFromLocationName(query, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    Address address = addresses.get(0);
                    GeoPoint searchPoint = new GeoPoint(address.getLatitude(), address.getLongitude());

                    runOnUiThread(() -> {
                        map.getController().animateTo(searchPoint);
                        map.getController().setZoom(16.0);

                        Marker searchMarker = new Marker(map);
                        searchMarker.setPosition(searchPoint);
                        searchMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                        searchMarker.setTitle(address.getFeatureName() != null ? address.getFeatureName() : query);
                        if (address.getAddressLine(0) != null) {
                            searchMarker.setSnippet(address.getAddressLine(0));
                        }
                        map.getOverlays().add(searchMarker);
                        map.invalidate();
                        searchMarker.showInfoWindow();
                        Toast.makeText(OpenStreetMapActivity.this,
                                "Ubicación encontrada: " + query,
                                Toast.LENGTH_SHORT).show();
                    });
                } else {
                    runOnUiThread(() -> Toast.makeText(OpenStreetMapActivity.this,
                            "No se encontraron resultados para: " + query,
                            Toast.LENGTH_SHORT).show());
                }
            } catch (IOException e) {
                runOnUiThread(() -> Toast.makeText(OpenStreetMapActivity.this,
                        "Error al buscar la ubicación",
                        Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void centerOnUserLocation() {
        if (hasLocationPermission()) {
            if (myLocationOverlay != null && myLocationOverlay.getMyLocation() != null) {
                map.getController().animateTo(myLocationOverlay.getMyLocation());
                map.getController().setZoom(16.0);
            } else {
                Toast.makeText(this, "Obteniendo ubicación GPS...", Toast.LENGTH_SHORT).show();
            }
        } else {
            checkAndRequestLocationPermissions();
        }
    }

    private void showLayerPopupMenu(FloatingActionButton anchor) {
        PopupMenu popup = new PopupMenu(OpenStreetMapActivity.this, anchor);
        popup.getMenu().add(0, 1, 0, "Standard OSM (Mapnik)");
        popup.getMenu().add(0, 2, 1, "OSM Francia");
        popup.getMenu().add(0, 3, 2, "OpenTopoMap");
        popup.getMenu().add(0, 4, 3, "CartoDB Light");

        popup.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == 1) {
                map.setTileSource(TileSourceFactory.MAPNIK);
            } else if (itemId == 2) {
                map.setTileSource(OSM_FRANCE);
            } else if (itemId == 3) {
                map.setTileSource(TileSourceFactory.OpenTopo);
            } else if (itemId == 4) {
                map.setTileSource(CARTO_LIGHT);
            }
            map.invalidate();
            return true;
        });
        popup.show();
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void checkAndRequestLocationPermissions() {
        if (!hasLocationPermission()) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQUEST_LOCATION_PERMISSION);
        } else {
            if (myLocationOverlay != null) {
                myLocationOverlay.enableMyLocation();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_LOCATION_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                if (myLocationOverlay != null) {
                    myLocationOverlay.enableMyLocation();
                    myLocationOverlay.enableFollowLocation();
                }
            } else {
                Toast.makeText(this, "Permiso de ubicación denegado", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (map != null) {
            map.onResume();
        }
        if (myLocationOverlay != null && hasLocationPermission()) {
            myLocationOverlay.enableMyLocation();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (map != null) {
            map.onPause();
        }
        if (myLocationOverlay != null) {
            myLocationOverlay.disableMyLocation();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executorService.shutdown();
    }
}
