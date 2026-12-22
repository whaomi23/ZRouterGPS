// =========================================================================
// OPERATIONS GLOBE (CDMX -> MONTERREY, N.L.)
// =========================================================================
const zrouterGlobeOrigin = { longitude: -99.1332, latitude: 19.4326 };
const zrouterGlobeDestination = { longitude: -100.3161, latitude: 25.6866 };
let zrouterGlobeChart = null;
let zrouterGlobePoints = null;
let zrouterGlobeLoadFailed = false;

function getGlobeOperationPosition() {
  const progress = Math.min(1, Math.max(0, state.operation.progress));
  return {
    longitude: zrouterGlobeOrigin.longitude
      + (zrouterGlobeDestination.longitude - zrouterGlobeOrigin.longitude) * progress,
    latitude: zrouterGlobeOrigin.latitude
      + (zrouterGlobeDestination.latitude - zrouterGlobeOrigin.latitude) * progress,
  };
}

function getGlobePointData() {
  const truckPosition = getGlobeOperationPosition();
  return [
    {
      title: 'CDMX',
      radius: 5,
      color: am5.color(0xa855f7),
      geometry: {
        type: 'Point',
        coordinates: [zrouterGlobeOrigin.longitude, zrouterGlobeOrigin.latitude],
      },
    },
    {
      title: 'MTY',
      radius: 5,
      color: am5.color(0x22d3ee),
      geometry: {
        type: 'Point',
        coordinates: [zrouterGlobeDestination.longitude, zrouterGlobeDestination.latitude],
      },
    },
    {
      title: state.operation.trailer,
      radius: 7,
      color: am5.color(0xffffff),
      geometry: {
        type: 'Point',
        coordinates: [truckPosition.longitude, truckPosition.latitude],
      },
    },
  ];
}

function initializeOperationsGlobe() {
  const globeElement = document.getElementById('operationsMapGlobe');
  const errorElement = document.getElementById('operationsGlobeError');
  if (!globeElement || zrouterGlobeLoadFailed) return;

  if (
    !window.am5
    || !window.am5map
    || !window.am5geodata_worldLow
    || !window.am5themes_Animated
    || !window.am5themes_ResponsiveMax
  ) {
    zrouterGlobeLoadFailed = true;
    errorElement?.classList.remove('hidden');
    return;
  }

  const root = am5.Root.new('operationsMapGlobe');
  const responsive = am5themes_ResponsiveMax.new(root);
  root.setThemes([
    am5themes_Animated.new(root),
    responsive,
  ]);
  root.interfaceColors.setAll({
    primaryButton: am5.color(0x2a3042),
    primaryButtonHover: am5.color(0x3a4259),
    primaryButtonDown: am5.color(0x485170),
    primaryButtonActive: am5.color(0x485170),
    primaryButtonStroke: am5.color(0x4a5370),
    primaryButtonText: am5.color(0xe6e8f0),
    primaryButtonDisabled: am5.color(0x1c2030),
    primaryButtonTextDisabled: am5.color(0x5c6278),
  });

  const reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const chart = root.container.children.push(am5map.MapChart.new(root, {
    projection: am5map.geoOrthographic(),
    panX: 'rotateX',
    panY: 'rotateY',
    wheelY: 'zoom',
    zoomLevel: 0.1,
    homeZoomLevel: 0.9,
    autoHome: true,
    minZoomLevel: 0.5,
    animations: reduceMotion ? [] : [
      { key: 'rotationX', from: 0, to: 360, duration: 120000, loops: 0 },
    ],
  }));

  const glowSeries = chart.series.push(am5map.MapPolygonSeries.new(root, {}));
  glowSeries.mapPolygons.template.setAll({
    fill: am5.color(0x0b1a33),
    fillOpacity: 1,
    strokeOpacity: 0,
    shadowColor: am5.color(0x6fa8ff),
    shadowBlur: 40,
    shadowOpacity: 0.7,
  });
  glowSeries.data.push({
    geometry: am5map.getGeoRectangle(90, 180, -90, -180),
  });

  chart.series.push(am5map.MapRasterSeries.new(root, {
    src: 'https://cdn.amcharts.com/lib/5/geodata/images/earthDay2048.jpg',
  }));

  const polygonSeries = chart.series.push(am5map.MapPolygonSeries.new(root, {
    geoJSON: am5geodata_worldLow,
  }));
  polygonSeries.mapPolygons.template.setAll({
    fillOpacity: 0,
    stroke: am5.color(0xffffff),
    strokeWidth: 0.5,
    strokeOpacity: 0.6,
    tooltipText: '{name}',
    focusable: true,
    focusableGroup: 'countries',
    hoverOnFocus: true,
    ariaLabel: '{name}',
  });

  const routeSeries = chart.series.push(am5map.MapLineSeries.new(root, {
    lineType: 'curved',
  }));
  routeSeries.mapLines.template.setAll({
    stroke: am5.color(0xc084fc),
    strokeWidth: 2.5,
    strokeOpacity: 0.9,
    altitude: 150000,
  });
  routeSeries.data.setAll([{
    geometry: {
      type: 'LineString',
      coordinates: [
        [zrouterGlobeOrigin.longitude, zrouterGlobeOrigin.latitude],
        [zrouterGlobeDestination.longitude, zrouterGlobeDestination.latitude],
      ],
    },
  }]);

  const pointSeries = chart.series.push(am5map.MapPointSeries.new(root, {}));
  pointSeries.bullets.push((bulletRoot, series, dataItem) => {
    const point = dataItem.dataContext;
    const marker = am5.Container.new(bulletRoot, {});
    marker.children.push(am5.Circle.new(bulletRoot, {
      radius: point.radius,
      fill: point.color,
      stroke: am5.color(0xffffff),
      strokeWidth: 1.5,
      tooltipText: point.title,
      cursorOverStyle: 'pointer',
    }));
    marker.children.push(am5.Label.new(bulletRoot, {
      text: point.title,
      centerX: am5.p50,
      y: -22,
      fill: am5.color(0xffffff),
      fontSize: 10,
      fontWeight: '600',
    }));
    return am5.Bullet.new(bulletRoot, { sprite: marker });
  });
  pointSeries.data.setAll(getGlobePointData());

  const credit = chart.children.push(am5.Label.new(root, {
    text: 'Imagery: NASA Earth Observatory',
    fontSize: 12,
    fill: am5.color(0xffffff),
    fillOpacity: 0.6,
    x: am5.p100,
    centerX: am5.p100,
    dx: -10,
    y: 10,
  }));

  const zoomControl = chart.set('zoomControl', am5map.ZoomControl.new(root, {}));
  zoomControl.homeButton.set('visible', true);
  responsive.addRule({
    relevant: (width) => width < 600,
    applying: () => {
      credit.setAll({
        x: 0,
        centerX: 0,
        dx: 10,
        y: am5.p100,
        centerY: am5.p100,
        dy: -10,
        fontSize: 10,
        maxWidth: 100,
        oversizedBehavior: 'wrap',
      });
    },
    removing: () => {
      credit.setAll({
        x: am5.p100,
        centerX: am5.p100,
        dx: -10,
        y: 10,
        centerY: 0,
        dy: 0,
        fontSize: 12,
        maxWidth: undefined,
        oversizedBehavior: 'none',
      });
    },
  });

  chart.setAll({
    focusable: true,
    ariaLabel: 'Globo interactivo con imagen satelital y fronteras de países.',
  });
  if (!reduceMotion) chart.appear(1000, 100);

  zrouterGlobeChart = chart;
  zrouterGlobePoints = pointSeries;
  errorElement?.classList.add('hidden');
}

function focusWaypoint(nodeKey) {
  const truckPosition = getGlobeOperationPosition();
  const targets = {
    cdmx: { ...zrouterGlobeOrigin, label: 'Origen CDMX' },
    truck: { ...truckPosition, label: `Unidad ${state.operation.trailer}` },
    mty: { ...zrouterGlobeDestination, label: 'Destino Monterrey, N.L.' },
  };
  const target = targets[nodeKey] || targets.truck;
  state.operation.focusNode = nodeKey;
  zrouterGlobeChart?.zoomToGeoPoint(
    { longitude: target.longitude, latitude: target.latitude },
    2.2,
  );
  showToast(`Foco del globo: ${target.label}`, 'Vista centrada en el punto seleccionado', 'cyan');
}

function renderOperationsMap() {
  const globeElement = document.getElementById('operationsMapGlobe');
  const statusLabel = document.getElementById('mapTelemetryStatus');
  const gpsBtn = document.getElementById('gpsToggleBtn');
  if (!globeElement) return;

  const position = getGlobeOperationPosition();
  const progress = Math.min(1, Math.max(0, state.operation.progress));
  const kmCovered = Math.round(state.operation.distanceKm * progress);
  if (statusLabel) {
    statusLabel.textContent = `${Math.round(progress * 100)}% (${kmCovered}/${state.operation.distanceKm} km) • ${position.latitude.toFixed(4)}°N, ${position.longitude.toFixed(4)}°W • ${state.operation.speedKmh} km/h • Alt ${state.operation.altitudeM}m`;
  }
  if (gpsBtn) {
    gpsBtn.textContent = state.realTimeGps ? 'GPS · En tiempo real' : 'GPS · En pausa';
  }

  if (!zrouterGlobeChart) initializeOperationsGlobe();
  if (zrouterGlobePoints) zrouterGlobePoints.data.setAll(getGlobePointData());
}

function resetMapCamera() {
  zrouterGlobeChart?.zoomToGeoPoint({ longitude: 0, latitude: 0 }, 0.9);
  state.operation.focusNode = 'truck';
  showToast('Globo centrado', 'Vista global restablecida', 'violet');
}

function toggleRealTimeGps() {
  state.realTimeGps = !state.realTimeGps;
  renderOperationsMap();
  showToast(
    state.realTimeGps ? 'Telemetría GPS en tiempo real activada' : 'Telemetría GPS en pausa',
    `Unidad ${state.operation.trailer}`,
    state.realTimeGps ? 'emerald' : 'amber',
  );
}

function triggerPulseEvent() {
  state.operation.progress = state.operation.progress >= 0.92
    ? 0.16
    : Number((state.operation.progress + 0.04).toFixed(2));
  state.operation.speedKmh = Math.floor(80 + Math.random() * 14);
  state.operation.altitudeM = Math.floor(1180 + Math.random() * 680);
  state.systemHealth.secondsSinceUpdate = 1;

  state.recentEvents.unshift({
    id: Date.now(),
    title: `Pulso GPS ${state.operation.trailer} (${Math.round(state.operation.progress * 100)}%)`,
    time: 'Hace 1 seg',
    color: '#10b981',
    view: 'websockets',
  });
  if (state.recentEvents.length > 6) state.recentEvents.pop();

  if (state.activeView === 'inicio') {
    renderOperationsMap();
    updateLastSeenLabel();
  }
  showToast('Pulso WebSocket / GPS emitido', `${state.operation.folio} • ${state.operation.speedKmh} km/h`, 'emerald');
}
