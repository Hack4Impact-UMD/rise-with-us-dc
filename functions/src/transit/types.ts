/*
 * functions/src/transit/types.ts
 *
 * Shared types for the WMATA-only route endpoint.
 *
 * Two families live here:
 *  - Google*  : the small slice of the Google Routes API (computeRoutes, TRANSIT)
 *               response we read. Everything is optional because the response is
 *               untrusted input: Routes omits zero values and may omit anything else.
 *  - the rest : the normalized JSON this endpoint returns. The apps never see
 *               Google's raw response.
*/

// ---- Google Routes API (partial, untrusted) ----

export interface GoogleLatLng {
  latitude?: number;
  longitude?: number;
}

export interface GoogleLocation {
  latLng?: GoogleLatLng;
}

export interface GoogleAgency {
  name?: string;
  uri?: string;
  phoneNumber?: string;
}

export interface GoogleTransitStop {
  name?: string;
  location?: GoogleLocation;
}

export interface GoogleTransitDetails {
  stopDetails?: {
    arrivalStop?: GoogleTransitStop;
    departureStop?: GoogleTransitStop;
    arrivalTime?: string;
    departureTime?: string;
  };
  headsign?: string;
  transitLine?: {
    agencies?: GoogleAgency[];
    name?: string;
    nameShort?: string;
    color?: string;
    textColor?: string;
    vehicle?: { type?: string; name?: { text?: string } };
  };
  stopCount?: number;
}

export interface GoogleStep {
  travelMode?: string;
  // Duration string such as "1563s". Zero values are omitted by Routes.
  staticDuration?: string;
  distanceMeters?: number;
  startLocation?: GoogleLocation;
  endLocation?: GoogleLocation;
  navigationInstruction?: { instructions?: string; maneuver?: string };
  transitDetails?: GoogleTransitDetails;
}

export interface GoogleLeg {
  startLocation?: GoogleLocation;
  endLocation?: GoogleLocation;
  steps?: GoogleStep[];
}

export interface GoogleRoute {
  duration?: string;
  distanceMeters?: number;
  legs?: GoogleLeg[];
}

// ---- Normalized response ----

export interface RoutePoint {
  lat: number;
  lng: number;
}

// Where a step starts or ends. [name] is a stop/station name, or the address the
// person typed at the two ends of the trip; null when there is nothing to show.
export interface RouteLocation {
  name: string | null;
  location: RoutePoint | null;
}

interface BaseStep {
  // Position in the route, starting at 0.
  index: number;
  durationSeconds: number;
  distanceMeters: number;
  start: RouteLocation;
  end: RouteLocation;
}

export interface WalkingStep extends BaseStep {
  type: "walking";
  instruction: string | null;
  // True when this walk sits between two transit steps (e.g. changing platforms).
  isTransfer: boolean;
}

export interface TransitStep extends BaseStep {
  type: "transit";
  // Always "WMATA": the route is rejected before this point if it isn't.
  agency: "WMATA";
  line: {
    name: string | null;
    shortName: string | null;
    color: string | null;
    textColor: string | null;
    // Google's vehicle type, e.g. SUBWAY or BUS.
    vehicleType: string | null;
  };
  headsign: string | null;
  // RFC 3339 timestamps from Google, when it provides them.
  departureTime: string | null;
  arrivalTime: string | null;
  stopCount: number | null;
}

export type RouteStep = WalkingStep | TransitStep;

export interface NormalizedRoute {
  durationSeconds: number;
  distanceMeters: number;
  // Number of times the rider changes between transit vehicles.
  transferCount: number;
  walkingDurationSeconds: number;
  walkingDistanceMeters: number;
  start: RouteLocation;
  end: RouteLocation;
  steps: RouteStep[];
}

export interface TransitRouteResponse {
  route: NormalizedRoute;
  meta: {
    // How many routes Google returned (the first one plus its alternatives).
    alternativesEvaluated: number;
    // How many of them passed the WMATA-only check.
    wmataOnlyAlternatives: number;
  };
}
