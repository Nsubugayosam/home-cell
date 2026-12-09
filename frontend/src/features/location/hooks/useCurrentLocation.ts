"use client";

import { useCallback, useState } from "react";
import { browserLocationService } from "../services/browserLocationService";
import type { Coordinates, LocationStatus } from "../types/location.types";

export function useCurrentLocation() {
  const [status, setStatus] = useState<LocationStatus>("idle");
  const [coordinates, setCoordinates] = useState<Coordinates | null>(null);
  const [error, setError] = useState<string | null>(null);

  const requestLocation = useCallback(async () => {
    if (!browserLocationService.isSupported()) {
      setStatus("unavailable");
      setError("Geolocation is not supported by your browser.");
      return null;
    }

    setStatus("requesting");
    setError(null);
    try {
      const coords = await browserLocationService.getCurrentPosition();
      setCoordinates(coords);
      setStatus("granted");
      return coords;
    } catch (err) {
      const code = (err as GeolocationPositionError)?.code;
      setStatus(code === 1 ? "denied" : "unavailable");
      setError(
        code === 1
          ? "Location permission was denied. You can enter coordinates manually below."
          : "Unable to determine your current location."
      );
      return null;
    }
  }, []);

  const setManualCoordinates = useCallback((lat: number, lng: number) => {
    setCoordinates({ latitude: lat, longitude: lng });
    setStatus("granted");
    setError(null);
  }, []);

  return { status, coordinates, error, requestLocation, setManualCoordinates };
}
