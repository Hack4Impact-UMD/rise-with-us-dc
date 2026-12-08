package org.hack4impact.risedc.core.data.transit.plan

import org.hack4impact.risedc.core.data.model.LatLng
import org.hack4impact.risedc.core.data.model.Place

/*
 * Transitous's answers to two live /api/v6/plan requests on 2026-12-07 for 2026-12-08 at 14:00 UTC (public places),
 * cut down to the fields the app reads: Freedom Plaza to Eastern Market (walk, Orange line, walk), and Union
 * Station to Stamp Student Union (Red line, Yellow line, the P10 bus).
 */

val FREEDOM_PLAZA = LatLng(38.89618, -77.03081)
val EASTERN_MARKET = Place("eastern-market", "Eastern Market", 38.8865549, -76.9965077)
val UNION_STATION = LatLng(38.8977, -77.0063)
val STAMP = Place("stamp", "Stamp Student Union", 38.98806, -76.94477)

/** When both requests were made for. */
const val PLANNED_AT = "2026-12-08T14:00:00Z"

const val ORANGE_LINE_TRIP = """{
 "itineraries": [
  {
   "duration": 1200,
   "startTime": "2026-12-08T14:02:00Z",
   "endTime": "2026-12-08T14:22:00Z",
   "legs": [
    {
     "mode": "WALK",
     "from": {
      "name": "START",
      "lat": 38.89618,
      "lon": -77.03081
     },
     "to": {
      "name": "Metro Center",
      "stopId": "us-dc-WMATA-rail_PF_C01_C",
      "lat": 38.89811000000001,
      "lon": -77.02807999999999
     },
     "duration": 420,
     "startTime": "2026-12-08T14:02:00Z",
     "endTime": "2026-12-08T14:09:00Z",
     "distance": 438.0,
     "legGeometry": {
      "points": "ie`eiArxq|qCC_SGgj@??GmC??MsE??MoE??HcB??iDHuw@K??@av@???wV??gAA??aD???iD@??_A???W???@oA??@kB??ef@A",
      "precision": 6
     },
     "steps": [
      {
       "distance": 87.0,
       "streetName": "",
       "polyline": {
        "points": "ie`eiArxq|qCC_SGgj@",
        "precision": 6
       }
      },
      {
       "distance": 6.0,
       "streetName": "",
       "polyline": {
        "points": "ue`eiAjyo|qCGmC",
        "precision": 6
       }
      },
      {
       "distance": 9.0,
       "streetName": "",
       "polyline": {
        "points": "}e`eiA|to|qCMsE",
        "precision": 6
       }
      },
      {
       "distance": 9.0,
       "streetName": "",
       "polyline": {
        "points": "kf`eiAhno|qCMoE",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "yf`eiAxgo|qCHcB",
        "precision": 6
       }
      },
      {
       "distance": 110.0,
       "streetName": "",
       "polyline": {
        "points": "of`eiAtdo|qCiDHuw@K",
        "precision": 6
       }
      },
      {
       "distance": 76.0,
       "streetName": "",
       "polyline": {
        "points": "odbeiArdo|qC@av@",
        "precision": 6
       }
      },
      {
       "distance": 33.0,
       "streetName": "",
       "polyline": {
        "points": "mdbeiApmm|qC?wV",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "mdbeiAxul|qCgAA",
        "precision": 6
       }
      },
      {
       "distance": 9.0,
       "streetName": "",
       "polyline": {
        "points": "ufbeiAvul|qCaD?",
        "precision": 6
       }
      },
      {
       "distance": 9.0,
       "streetName": "",
       "polyline": {
        "points": "wkbeiAvul|qCiD@",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "aqbeiAxul|qC_A?",
        "precision": 6
       }
      },
      {
       "distance": 1.0,
       "streetName": "",
       "polyline": {
        "points": "asbeiAxul|qCW?",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "ysbeiAxul|qC@oA",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "wsbeiAhsl|qC@kB",
        "precision": 6
       }
      },
      {
       "distance": 69.0,
       "streetName": "",
       "polyline": {
        "points": "usbeiA|ol|qCef@A",
        "precision": 6
       }
      }
     ],
     "intermediateStops": []
    },
    {
     "mode": "SUBWAY",
     "from": {
      "name": "Metro Center",
      "stopId": "us-dc-WMATA-rail_PF_C01_C",
      "lat": 38.89811000000001,
      "lon": -77.02807999999999
     },
     "to": {
      "name": "Eastern Market",
      "stopId": "us-dc-WMATA-rail_PF_D06_C",
      "lat": 38.88462399999999,
      "lon": -76.99607
     },
     "duration": 540,
     "startTime": "2026-12-08T14:09:00Z",
     "endTime": "2026-12-08T14:18:00Z",
     "headsign": "New Carrollton",
     "tripTo": {
      "name": "New Carrollton",
      "stopId": "us-dc-WMATA-rail_PF_D13_C",
      "lat": 38.948025,
      "lon": -76.871864
     },
     "routeId": "us-dc-WMATA-rail_ORANGE",
     "routeShortName": "O",
     "routeLongName": "Orange",
     "agencyName": "WMATA",
     "intermediateStops": [
      {
       "name": "Federal Triangle",
       "stopId": "us-dc-WMATA-rail_PF_D01_C",
       "lat": 38.893826,
       "lon": -77.02812999999999
      },
      {
       "name": "Smithsonian",
       "stopId": "us-dc-WMATA-rail_PF_D02_1",
       "lat": 38.888439999999996,
       "lon": -77.02868
      },
      {
       "name": "L'Enfant Plaza",
       "stopId": "us-dc-WMATA-rail_PF_D03_C",
       "lat": 38.88483999999999,
       "lon": -77.02208999999999
      },
      {
       "name": "Federal Center SW",
       "stopId": "us-dc-WMATA-rail_PF_D04_C",
       "lat": 38.88506699999999,
       "lon": -77.01594
      },
      {
       "name": "Capitol South",
       "stopId": "us-dc-WMATA-rail_PF_D05_C",
       "lat": 38.88506699999999,
       "lon": -77.00521
      }
     ],
     "legGeometry": {
      "points": "{zceiA~ml|qCcKR?S?Rz}A?j~AnAvfBR?s@?r@vy@?|Qz@fTfE`OzEfw@r\\nQfFvIxArKp@zKHjKq@lUsD|tBce@iA{JhAzJzT{EzTkGhQ_I~MkIhMoKjLwLhHqJxG{JnIePfHwQ~FkRvFiXvDqYjBc[Zsb@G_pCN?O?EooBsA{^aHksAeAwj@?yrC\\?]??icQxB?yB??euDm@_]_Cm[cEk\\_PgaAgDoZ{A{^d@c`@dDo_@~CcQzEsSbj@shBnBcG",
      "precision": 6
     },
     "steps": []
    },
    {
     "mode": "WALK",
     "from": {
      "name": "Eastern Market",
      "stopId": "us-dc-WMATA-rail_PF_D06_C",
      "lat": 38.88462399999999,
      "lon": -76.99607
     },
     "to": {
      "name": "END",
      "lat": 38.8865549,
      "lon": -76.9965077
     },
     "duration": 240,
     "startTime": "2026-12-08T14:18:00Z",
     "endTime": "2026-12-08T14:22:00Z",
     "distance": 239.0,
     "legGeometry": {
      "points": "_pidiA~}mzqCsCE??aBe@??gBi@??QCMC??y@W??gAtC??Sl@??o@nB??g@bC??[vA??_@???k^F??q^D??iCS??wAMk@G???pA??uA@??{L???_A@??aA???cA???sA????V???p@uA?",
      "precision": 6
     },
     "steps": [
      {
       "distance": 8.0,
       "streetName": "",
       "polyline": {
        "points": "_pidiA~}mzqCsCE",
        "precision": 6
       }
      },
      {
       "distance": 6.0,
       "streetName": "",
       "polyline": {
        "points": "stidiAx}mzqCaBe@",
        "precision": 6
       }
      },
      {
       "distance": 6.0,
       "streetName": "",
       "polyline": {
        "points": "uwidiAr|mzqCgBi@",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "}zidiAh{mzqCQCMC",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "}{idiA`{mzqCy@W",
        "precision": 6
       }
      },
      {
       "distance": 8.0,
       "streetName": "",
       "polyline": {
        "points": "w}idiAhzmzqCgAtC",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "_`jdiA~~mzqCSl@",
        "precision": 6
       }
      },
      {
       "distance": 6.0,
       "streetName": "",
       "polyline": {
        "points": "s`jdiAl`nzqCo@nB",
        "precision": 6
       }
      },
      {
       "distance": 6.0,
       "streetName": "",
       "polyline": {
        "points": "cbjdiA|cnzqCg@bC",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "kcjdiA`hnzqC[vA",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "gdjdiAxjnzqC_@?",
        "precision": 6
       }
      },
      {
       "distance": 56.0,
       "streetName": "",
       "polyline": {
        "points": "gejdiAxjnzqCk^F",
        "precision": 6
       }
      },
      {
       "distance": 56.0,
       "streetName": "",
       "polyline": {
        "points": "sdkdiA`knzqCq^D",
        "precision": 6
       }
      },
      {
       "distance": 8.0,
       "streetName": "",
       "polyline": {
        "points": "edldiAfknzqCiCS",
        "precision": 6
       }
      },
      {
       "distance": 7.0,
       "streetName": "",
       "polyline": {
        "points": "ohldiArjnzqCwAMk@G",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "slldiA|inzqC?pA",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "slldiAnlnzqCuA@",
        "precision": 6
       }
      },
      {
       "distance": 25.0,
       "streetName": "",
       "polyline": {
        "points": "ioldiAplnzqC{L?",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "e}ldiAplnzqC_A@",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "e_mdiArlnzqCaA?",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "gamdiArlnzqCcA?",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "kcmdiArlnzqCsA?",
        "precision": 6
       }
      },
      {
       "distance": 1.0,
       "streetName": "",
       "polyline": {
        "points": "_fmdiArlnzqC?V",
        "precision": 6
       }
      },
      {
       "distance": 7.0,
       "streetName": "",
       "polyline": {
        "points": "_fmdiAjmnzqC?p@uA?",
        "precision": 6
       }
      }
     ],
     "intermediateStops": []
    }
   ]
  }
 ]
}"""

const val RED_YELLOW_BUS_TRIP = """{
 "itineraries": [
  {
   "duration": 3180,
   "startTime": "2026-12-08T14:01:00Z",
   "endTime": "2026-12-08T14:54:00Z",
   "legs": [
    {
     "mode": "WALK",
     "from": {
      "name": "START",
      "lat": 38.8977,
      "lon": -77.0063
     },
     "to": {
      "name": "Union Station",
      "stopId": "us-dc-WMATA-rail_PF_B03_C",
      "lat": 38.897487999999996,
      "lon": -77.00746000000001
     },
     "duration": 240,
     "startTime": "2026-12-08T14:01:00Z",
     "endTime": "2026-12-08T14:05:00Z",
     "distance": 272.0,
     "legGeometry": {
      "points": "uaceiAp|a{qCJs@??DUnA\\v@yF??vA^tKpC??aDhVgDhWm@pEc@zC??xMfD??zBn@??v@R??`AV??D@??vA`@??v@T??Kz@EZQhA]tA_@t@{@n@cA\\s@Fs@O}@i@w@w@W[KI??i@tD??c@Kc@IkEmAoDaA??lBXjCRf@EEY??",
      "precision": 6
     },
     "steps": [
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "uaceiAp|a{qCJs@",
        "precision": 6
       }
      },
      {
       "distance": 17.0,
       "streetName": "",
       "polyline": {
        "points": "iaceiA|za{qCDUnA\\v@yF",
        "precision": 6
       }
      },
      {
       "distance": 29.0,
       "streetName": "",
       "polyline": {
        "points": "{|beiAjsa{qCvA^tKpC",
        "precision": 6
       }
      },
      {
       "distance": 85.0,
       "streetName": "",
       "polyline": {
        "points": "mmbeiA|xa{qCaDhVgDhWm@pEc@zC",
        "precision": 6
       }
      },
      {
       "distance": 27.0,
       "streetName": "",
       "polyline": {
        "points": "izbeiA~sc{qCxMfD",
        "precision": 6
       }
      },
      {
       "distance": 7.0,
       "streetName": "",
       "polyline": {
        "points": "okbeiAfyc{qCzBn@",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "sgbeiAvzc{qCv@R",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "{ebeiAj{c{qC`AV",
        "precision": 6
       }
      },
      {
       "distance": 0.0,
       "streetName": "",
       "polyline": {
        "points": "ycbeiAb|c{qCD@",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "scbeiAd|c{qCvA`@",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "{`beiAf}c{qCv@T",
        "precision": 6
       }
      },
      {
       "distance": 39.0,
       "streetName": "",
       "polyline": {
        "points": "c_beiA|}c{qCKz@EZQhA]tA_@t@{@n@cA\\s@Fs@O}@i@w@w@W[KI",
        "precision": 6
       }
      },
      {
       "distance": 8.0,
       "streetName": "",
       "polyline": {
        "points": "gnbeiAhed{qCi@tD",
        "precision": 6
       }
      },
      {
       "distance": 26.0,
       "streetName": "",
       "polyline": {
        "points": "qobeiA~jd{qCc@Kc@IkEmAoDaA",
        "precision": 6
       }
      },
      {
       "distance": 17.0,
       "streetName": "",
       "polyline": {
        "points": "u}beiAxed{qClBXjCRf@EEY??",
        "precision": 6
       }
      }
     ],
     "intermediateStops": []
    },
    {
     "mode": "SUBWAY",
     "from": {
      "name": "Union Station",
      "stopId": "us-dc-WMATA-rail_PF_B03_C",
      "lat": 38.897487999999996,
      "lon": -77.00746000000001
     },
     "to": {
      "name": "Fort Totten",
      "stopId": "us-dc-WMATA-rail_PF_B06_C",
      "lat": 38.951789999999995,
      "lon": -77.00215
     },
     "duration": 540,
     "startTime": "2026-12-08T14:05:00Z",
     "endTime": "2026-12-08T14:14:00Z",
     "headsign": "Glenmont",
     "tripTo": {
      "name": "Glenmont",
      "stopId": "us-dc-WMATA-rail_PF_B11_C",
      "lat": 39.06176,
      "lon": -77.05354
     },
     "routeId": "us-dc-WMATA-rail_RED",
     "routeShortName": "R",
     "routeLongName": "Red",
     "agencyName": "WMATA",
     "intermediateStops": [
      {
       "name": "NoMa-Gallaudet U",
       "stopId": "us-dc-WMATA-rail_PF_B35_C",
       "lat": 38.90661,
       "lon": -77.00331
      },
      {
       "name": "Rhode Island Av",
       "stopId": "us-dc-WMATA-rail_PF_B04_C",
       "lat": 38.920906,
       "lon": -76.99594
      },
      {
       "name": "Brookland-CUA",
       "stopId": "us-dc-WMATA-rail_PF_B05_C",
       "lat": 38.933117,
       "lon": -76.99453000000001
      }
     ],
     "legGeometry": {
      "points": "_tbeiAfed{qCjFlBMp@Lq@{nBag@ysA_\\a_@wL_U{JgRwLsoA_`A}PoLiRkK_SkIaXwGcu@yKcQiDalC_r@iXgIeA{@wHb[vHc[s{@sb@seAce@_VkM_s@{c@}_Co`BiPoKqOwGkPcGqRgEg^gFoY_Cg^_E}]kGq^sI{EmBwWaM{dAkp@_^cPon@_S~CkS_DjS{eCiw@urAq^erB{m@uc@oKec@cGke@kCgd@?c|C~Msv@nFcqAbLo`@nFc_@zFcHvAKcBJbBgk@lLcu@hSmyDhoAcbHrwBerC`_AydI~eCm}Abe@fDcB",
      "precision": 6
     },
     "steps": []
    },
    {
     "mode": "WALK",
     "from": {
      "name": "Fort Totten",
      "stopId": "us-dc-WMATA-rail_PF_B06_C",
      "lat": 38.951789999999995,
      "lon": -77.00215
     },
     "to": {
      "name": "Fort Totten",
      "stopId": "us-dc-WMATA-rail_PF_E06_C",
      "lat": 38.951724999999996,
      "lon": -77.00316000000001
     },
     "duration": 120,
     "startTime": "2026-12-08T14:14:00Z",
     "endTime": "2026-12-08T14:16:00Z",
     "legGeometry": {
      "points": "",
      "precision": 6
     },
     "intermediateStops": [],
     "steps": []
    },
    {
     "mode": "SUBWAY",
     "from": {
      "name": "Fort Totten",
      "stopId": "us-dc-WMATA-rail_PF_E06_C",
      "lat": 38.951724999999996,
      "lon": -77.00316000000001
     },
     "to": {
      "name": "Hyattsville Crossing",
      "stopId": "us-dc-WMATA-rail_PF_E08_1",
      "lat": 38.965230000000005,
      "lon": -76.95642000000001
     },
     "duration": 420,
     "startTime": "2026-12-08T14:17:00Z",
     "endTime": "2026-12-08T14:24:00Z",
     "headsign": "Greenbelt",
     "tripTo": {
      "name": "Greenbelt",
      "stopId": "us-dc-WMATA-rail_PF_E10_C",
      "lat": 39.01108599999999,
      "lon": -76.91119400000002
     },
     "routeId": "us-dc-WMATA-rail_YELLOW",
     "routeShortName": "Y",
     "routeLongName": "Yellow",
     "agencyName": "WMATA",
     "intermediateStops": [
      {
       "name": "West Hyattsville",
       "stopId": "us-dc-WMATA-rail_PF_E07_1",
       "lat": 38.955245999999995,
       "lon": -76.96944
      }
     ],
     "legGeometry": {
      "points": "yqlhiAnx{zqCqEstAw`@~Bv`@_Ca@_Nyq@gkPkAme@e@y_@Fc`@t@oi@fNc{Djr@_hQ~Pk|D\\o_@u@}]cCa\\cEgY_F{TwFsRcHoQ_IwPgJ_OiKsNiLwLcMoKqQcLqVwL_|Bk_A~DuR_EtRmhAce@_X_IuUoFaWwBiWg@yQf@}TlBkcBhXi]rDiRn@iQGsQoA}OwByWcGsUsIuTwLwSgOiRcRsP{SgOoVuMoYiN_b@uJod@_Gwe@}B_g@Us\\FsyAjAw{LfBrjA",
      "precision": 6
     },
     "steps": []
    },
    {
     "mode": "WALK",
     "from": {
      "name": "Hyattsville Crossing",
      "stopId": "us-dc-WMATA-rail_PF_E08_1",
      "lat": 38.965230000000005,
      "lon": -76.95642000000001
     },
     "to": {
      "name": "Hyattsville Crossing+Bay D",
      "stopId": "us-dc-WMATA-bus_16323",
      "stopCode": "3003209",
      "lat": 38.965134000000006,
      "lon": -76.956436
     },
     "duration": 120,
     "startTime": "2026-12-08T14:24:00Z",
     "endTime": "2026-12-08T14:26:00Z",
     "distance": 1.0,
     "legGeometry": {
      "points": "a~fiiAfo`xqC?`@",
      "precision": 6
     },
     "steps": [
      {
       "distance": 1.0,
       "streetName": "Hyattsville Crossing",
       "polyline": {
        "points": "a~fiiAfo`xqC?`@",
        "precision": 6
       }
      }
     ],
     "intermediateStops": []
    },
    {
     "mode": "BUS",
     "from": {
      "name": "Hyattsville Crossing+Bay D",
      "stopId": "us-dc-WMATA-bus_16323",
      "stopCode": "3003209",
      "lat": 38.965134000000006,
      "lon": -76.956436
     },
     "to": {
      "name": "Baltimore Av+Rossborough Ln",
      "stopId": "us-dc-WMATA-bus_9746",
      "stopCode": "3002155",
      "lat": 38.98526,
      "lon": -76.93709600000001
     },
     "duration": 780,
     "startTime": "2026-12-08T14:28:00Z",
     "endTime": "2026-12-08T14:41:00Z",
     "headsign": "North to College Park",
     "tripTo": {
      "name": "College Park+Bay F",
      "stopId": "us-dc-WMATA-bus_28121",
      "stopCode": "3004385",
      "lat": 38.978024,
      "lon": -76.92758
     },
     "routeId": "us-dc-WMATA-bus_P10",
     "routeShortName": "P10",
     "routeLongName": "Baltimore Av",
     "agencyName": "WMATA",
     "intermediateStops": [
      {
       "name": "East-West Hwy+Belcrest Rd",
       "stopId": "us-dc-WMATA-bus_9184",
       "stopCode": "3001891",
       "lat": 38.966457,
       "lon": -76.95322000000002
      },
      {
       "name": "East-West Hwy+Queens Chapel Rd",
       "stopId": "us-dc-WMATA-bus_9179",
       "stopCode": "3001887",
       "lat": 38.966316000000006,
       "lon": -76.95017
      },
      {
       "name": "East-West Hwy+42 Av",
       "stopId": "us-dc-WMATA-bus_13497",
       "stopCode": "3002665",
       "lat": 38.966095,
       "lon": -76.94645000000001
      },
      {
       "name": "East-West Hwy+43 St",
       "stopId": "us-dc-WMATA-bus_9163",
       "stopCode": "3001877",
       "lat": 38.96594,
       "lon": -76.94407000000001
      },
      {
       "name": "Baltimore Av+Sheridan St",
       "stopId": "us-dc-WMATA-bus_9160",
       "stopCode": "3001874",
       "lat": 38.96568,
       "lon": -76.93886
      },
      {
       "name": "Baltimore Av+Underwood St",
       "stopId": "us-dc-WMATA-bus_9243",
       "stopCode": "3001920",
       "lat": 38.968258000000006,
       "lon": -76.93848
      },
      {
       "name": "Baltimore Av+Van Buren St",
       "stopId": "us-dc-WMATA-bus_21702",
       "stopCode": "3004341",
       "lat": 38.970085,
       "lon": -76.93818
      },
      {
       "name": "Baltimore Av+Amherst Rd",
       "stopId": "us-dc-WMATA-bus_9435",
       "stopCode": "3002016",
       "lat": 38.97279,
       "lon": -76.93775000000001
      },
      {
       "name": "Baltimore Av+Guilford Rd",
       "stopId": "us-dc-WMATA-bus_9559",
       "stopCode": "3002062",
       "lat": 38.97732,
       "lon": -76.93769000000002
      },
      {
       "name": "Baltimore Av+Hartwick Rd",
       "stopId": "us-dc-WMATA-bus_9602",
       "stopCode": "3002080",
       "lat": 38.979416,
       "lon": -76.93779
      },
      {
       "name": "Baltimore Av+Knox Rd",
       "stopId": "us-dc-WMATA-bus_9640",
       "stopCode": "3002099",
       "lat": 38.981052,
       "lon": -76.93782000000002
      }
     ],
     "legGeometry": {
      "points": "{wfiiAfp`xqCvAF?R?lL?lL?jM?vL?bB?jC?rDSjC?f@SvBg@bBSf@{@f@cBz@kCRcB?kCSoFg@?{@Sg@?SS{@Sg@Sg@Sg@g@SSg@g@S{@?{@?wBS_DR_DRwBRg@?{@R{@?{@?g@S{@?gJS_ISsDS{@?_ISRwM^sMTkMX_NRcGRoFHgJVsJDoJRgJR_DRoFHwGHwGRsIFaHJaH`@_NXkMSsIRcGRcG?sI\\wL\\wL?wGRkH?sDRsIRsI?cBRcGJwGNoGJkG?oFRcGRsMRcMR_NRkMf@_NF_IJ_IHwGVaHDaHRwGRcLRcLRiIJiINsIJsIRwGRoKVcGTcG`@cGRcGRwG`@mGXmGRwGR_I^sIV_IV_IR{J^wMZsMRkMRkMRwLRkMRkMHcGHoF?oAf@{JRgE?cBf@wGR_DRgEz@_Iz@sIz@sIz@_IRoAnAsIjCkMf@_DnA{EnAoFbBkHf@cBbBwGbBaHbBaHbBwG~CoKvB_I?SnAeFnAeFhAoFjAgFjAcFhAeFnAyFnA{E|A_IbBsIzAsI|A_InAcGnAoFnAcFnAgFcGRmGg@mGg@wGg@oFg@oFg@S?oFg@{Eg@{ESoFg@mIg@eI{@_Ig@cGg@cGg@{ESsI{@wGg@{ES{Eg@{ES{Eg@qESqEg@gESgEg@sDg@sIg@sI{@oFSuEg@mES{E{@{E{@oEg@eE[mE_@oEg@wGg@aH{@aHg@kCR_D{@oG{@kGg@gE]{D]gE_@_E[gESg@SwGSoFS{E[{E_@cBS}Fg@cG]{F]}Fg@sJ{@oJ{@gJg@wG]wG]sISsI?cG?sDSwGRwGRqG?iG?kHSgJ?oF?gJ?gJ?gJ?gJ?kH?kH?oG?kG?iG?qG?_J?{I?gJ?kH?uE?mE?sI?oE?sE?wG?cGRgE?sI?wBRgEkCoF?kH?cF?gF?sE?oE?qE?qE?uH?iH?oH?sH?_H?cH?wB?{JSgJ?gJRgJ?gJ?mG?mG?oGSkG?gJ?aF?}E?cF?_F?_I?uHRuH?_I?gES{G[yG_@eH]wG]qG]iG]uE_@uE[}Eg@qESsIoAkH{@oF{@oF{@iFcBaFcB_I{@gE?{E{@kCg@sDoAkHwBcBg@{FkCwFwBRwA",
      "precision": 6
     },
     "steps": []
    },
    {
     "mode": "WALK",
     "from": {
      "name": "Baltimore Av+Rossborough Ln",
      "stopId": "us-dc-WMATA-bus_9746",
      "stopCode": "3002155",
      "lat": 38.98526,
      "lon": -76.93709600000001
     },
     "to": {
      "name": "END",
      "lat": 38.98806,
      "lon": -76.94477
     },
     "duration": 780,
     "startTime": "2026-12-08T14:41:00Z",
     "endTime": "2026-12-08T14:54:00Z",
     "distance": 841.0,
     "legGeometry": {
      "points": "obnjiAbzzvqCkBq@??uGcC??aArE??WnA??Sz@??tAl@??}ApJ??q@nE??cBnKOl@??On@??K^??Mh@Y`B??x@tGz@dJ??v@pI^hE??ZtDHfN??b@hs@??BpHd@dO??EvB??AbA??EdB??Af@??DzC??u\\|v@oAtA??@rB??{_@zh@??sGxO??AvC??kA???kAA??sA???[@??aLN???r@??BfC??DvGaDB??Al@??a@@??wRdV??uAnE??ArR???pA???lA??H~B??JxGJh\\??@n@??D|B??DdB???r@??m@V??iAb@??kA???{@???s@A??sDd@??e@t@??aDP??pA|E?dG??@~CArC?d@",
      "precision": 6
     },
     "steps": [
      {
       "distance": 6.0,
       "streetName": "",
       "polyline": {
        "points": "obnjiAbzzvqCkBq@",
        "precision": 6
       }
      },
      {
       "distance": 16.0,
       "streetName": "Baltimore Avenue",
       "polyline": {
        "points": "{enjiApxzvqCuGcC",
        "precision": 6
       }
      },
      {
       "distance": 10.0,
       "streetName": "",
       "polyline": {
        "points": "qnnjiAltzvqCaArE",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "spnjiA`{zvqCWnA",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "kqnjiAp}zvqCSz@",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "_rnjiAl_{vqCtAl@",
        "precision": 6
       }
      },
      {
       "distance": 17.0,
       "streetName": "",
       "polyline": {
        "points": "ionjiAz`{vqC}ApJ",
        "precision": 6
       }
      },
      {
       "distance": 9.0,
       "streetName": "",
       "polyline": {
        "points": "grnjiAll{vqCq@nE",
        "precision": 6
       }
      },
      {
       "distance": 20.0,
       "streetName": "",
       "polyline": {
        "points": "ysnjiA|r{vqCcBnKOl@",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "mwnjiAz`|vqCOn@",
        "precision": 6
       }
      },
      {
       "distance": 1.0,
       "streetName": "",
       "polyline": {
        "points": "}wnjiAjb|vqCK^",
        "precision": 6
       }
      },
      {
       "distance": 7.0,
       "streetName": "",
       "polyline": {
        "points": "ixnjiAjc|vqCMh@Y`B",
        "precision": 6
       }
      },
      {
       "distance": 28.0,
       "streetName": "",
       "polyline": {
        "points": "qynjiAvg|vqCx@tGz@dJ",
        "precision": 6
       }
      },
      {
       "distance": 24.0,
       "streetName": "",
       "polyline": {
        "points": "{unjiAr{|vqCv@pI^hE",
        "precision": 6
       }
      },
      {
       "distance": 29.0,
       "streetName": "",
       "polyline": {
        "points": "csnjiAnl}vqCZtDHfN",
        "precision": 6
       }
      },
      {
       "distance": 72.0,
       "streetName": "",
       "polyline": {
        "points": "}qnjiAla~vqCb@hs@",
        "precision": 6
       }
      },
      {
       "distance": 36.0,
       "streetName": "",
       "polyline": {
        "points": "ypnjiAvu_wqCBpHd@dO",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "oonjiAno`wqCEvB",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "uonjiAfs`wqCAbA",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "wonjiAju`wqCEdB",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "}onjiApx`wqCAf@",
        "precision": 6
       }
      },
      {
       "distance": 7.0,
       "streetName": "",
       "polyline": {
        "points": "_pnjiAxy`wqCDzC",
        "precision": 6
       }
      },
      {
       "distance": 99.0,
       "streetName": "",
       "polyline": {
        "points": "yonjiAt~`wqCu\\|v@oAtA",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "_pojiAhybwqC@rB",
        "precision": 6
       }
      },
      {
       "distance": 82.0,
       "streetName": "",
       "polyline": {
        "points": "}oojiA||bwqC{_@zh@",
        "precision": 6
       }
      },
      {
       "distance": 28.0,
       "streetName": "",
       "polyline": {
        "points": "yppjiAxfdwqCsGxO",
        "precision": 6
       }
      },
      {
       "distance": 7.0,
       "streetName": "",
       "polyline": {
        "points": "mypjiArwdwqCAvC",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "oypjiAj|dwqCkA?",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "{{pjiAj|dwqCkAA",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "g~pjiAh|dwqCsA?",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "{`qjiAh|dwqC[@",
        "precision": 6
       }
      },
      {
       "distance": 23.0,
       "streetName": "",
       "polyline": {
        "points": "waqjiAj|dwqCaLN",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "ynqjiAz|dwqC?r@",
        "precision": 6
       }
      },
      {
       "distance": 6.0,
       "streetName": "",
       "polyline": {
        "points": "ynqjiAn~dwqCBfC",
        "precision": 6
       }
      },
      {
       "distance": 21.0,
       "streetName": "",
       "polyline": {
        "points": "unqjiAvbewqCDvGaDB",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "qsqjiArkewqCAl@",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "ssqjiA`mewqCa@@",
        "precision": 6
       }
      },
      {
       "distance": 48.0,
       "streetName": "",
       "polyline": {
        "points": "utqjiAbmewqCwRdV",
        "precision": 6
       }
      },
      {
       "distance": 10.0,
       "streetName": "",
       "polyline": {
        "points": "mhrjiAhdfwqCuAnE",
        "precision": 6
       }
      },
      {
       "distance": 27.0,
       "streetName": "",
       "polyline": {
        "points": "ckrjiAxjfwqCArR",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "ekrjiAl~fwqC?pA",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "ekrjiA~`gwqC?lA",
        "precision": 6
       }
      },
      {
       "distance": 6.0,
       "streetName": "",
       "polyline": {
        "points": "ekrjiAlcgwqCH~B",
        "precision": 6
       }
      },
      {
       "distance": 53.0,
       "streetName": "",
       "polyline": {
        "points": "{jrjiAlggwqCJxGJh\\",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "cjrjiApmhwqC@n@",
        "precision": 6
       }
      },
      {
       "distance": 5.0,
       "streetName": "",
       "polyline": {
        "points": "ajrjiA`ohwqCD|B",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "{irjiA~rhwqCDdB",
        "precision": 6
       }
      },
      {
       "distance": 2.0,
       "streetName": "",
       "polyline": {
        "points": "uirjiAdvhwqC?r@",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "uirjiAxwhwqCm@V",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "ckrjiApxhwqCiAb@",
        "precision": 6
       }
      },
      {
       "distance": 4.0,
       "streetName": "",
       "polyline": {
        "points": "mmrjiAtyhwqCkA?",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "yorjiAtyhwqC{@?",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "uqrjiAtyhwqCs@A",
        "precision": 6
       }
      },
      {
       "distance": 10.0,
       "streetName": "",
       "polyline": {
        "points": "isrjiAryhwqCsDd@",
        "precision": 6
       }
      },
      {
       "distance": 3.0,
       "streetName": "",
       "polyline": {
        "points": "}xrjiAxzhwqCe@t@",
        "precision": 6
       }
      },
      {
       "distance": 9.0,
       "streetName": "",
       "polyline": {
        "points": "czrjiAn|hwqCaDP",
        "precision": 6
       }
      },
      {
       "distance": 22.0,
       "streetName": "",
       "polyline": {
        "points": "e_sjiA`}hwqCpA|E?dG",
        "precision": 6
       }
      },
      {
       "distance": 14.0,
       "streetName": "",
       "polyline": {
        "points": "s|rjiAdliwqC@~CArC?d@",
        "precision": 6
       }
      }
     ],
     "intermediateStops": []
    }
   ]
  }
 ]
}"""
