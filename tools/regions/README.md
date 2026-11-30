# 행정구역 경계 데이터 (지도 줌 L1·L2)

`feature/map/src/main/assets/regions/korea-regions.json`은 지도 홈의 시·도(L1)·시·군·구(L2) 색칠에 쓰는 경계입니다.
결제가 어느 지역인지는 이 경계가 아니라 카카오 주소에서 뽑은 `Region`으로 정하고, 경계는 그림과 지역 누르기에만 씁니다.

## 출처 (지우지 마세요)

본 데이터는 통계청 통계지리정보서비스(SGIS, https://sgis.kostat.go.kr)에서 공공누리 제1유형으로 개방한
행정동 경계를 가공한 것이며(가공: vuski/admdongkor, https://github.com/vuski/admdongkor), CC BY 4.0으로 배포됩니다.
이 앱에서는 `ver20261001`(2026-10 기준) 행정동 경계를 시·도 / 시·군·구로 합치고 단순화했습니다.

- 2026-10 기준이라 광주광역시와 전라남도가 "전남광주통합특별시" 하나입니다. 주소의 시·도 이름은
  `RegionKeys.provinceKey`가 맞춥니다.
- 시·도 경계의 아주 작은 구멍(부산, 전남광주 각 1곳)은 그리지 않습니다.

## 다시 만드는 법

새 경계가 나오면 아래처럼 다시 만들고 `RegionSummaryTest`를 돌립니다 (Node.js 20+, Python 3).

```bash
curl -L -o hjd.geojson https://raw.githubusercontent.com/vuski/admdongkor/master/ver20261001/HangJeongDong_ver20261001.geojson
npx -y mapshaper@0.6.102 hjd.geojson -dissolve sidonm -simplify 1.5% keep-shapes -filter-slivers min-area=0.05km2 \
  -each 'lx=this.innerX, ly=this.innerY' -o provinces.json format=geojson precision=0.0001
npx -y mapshaper@0.6.102 hjd.geojson -each 'key=sidonm+"|"+sggnm' -dissolve key copy-fields=sidonm,sggnm \
  -simplify 3% keep-shapes -filter-slivers min-area=0.05km2 -each 'lx=this.innerX, ly=this.innerY' \
  -o districts.json format=geojson precision=0.0001
python3 tools/regions/pack.py provinces.json districts.json feature/map/src/main/assets/regions/korea-regions.json
```

`pack.py`는 GeoJSON을 앱이 읽는 작은 형식(`{"source", "provinces":[{n,l,r}], "districts":[{p,n,l,r}]}`,
`l` = 이름표 위치 [위도, 경도], `r` = 바깥 테두리마다 [위도, 경도, …])으로 바꿉니다.
