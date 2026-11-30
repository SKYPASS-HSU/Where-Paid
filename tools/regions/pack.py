"""mapshaper가 만든 시·도/시·군·구 GeoJSON을 앱 asset 형식으로 바꾼다. 사용법은 README.md."""
import json
import sys

SOURCE = (
    "통계청 통계지리정보서비스(SGIS, https://sgis.kostat.go.kr)에서 공공누리 제1유형으로 개방한 행정동 경계를 "
    "가공한 것이며(가공: vuski/admdongkor ver20261001, https://github.com/vuski/admdongkor), CC BY 4.0으로 "
    "배포됩니다. 이 앱에서 시·도/시·군·구로 합치고 단순화했습니다."
)


def rings(geometry):
    polygons = geometry["coordinates"] if geometry["type"] == "MultiPolygon" else [geometry["coordinates"]]
    result = []
    for polygon in polygons:
        outer = polygon[0]  # 구멍은 그리지 않는다
        if outer[0] == outer[-1]:
            outer = outer[:-1]
        flat = []
        for lng, lat in outer:
            flat += [round(lat, 4), round(lng, 4)]
        result.append(flat)
    return result


def label(props):
    return [round(props["ly"], 4), round(props["lx"], 4)]


def main(provinces_path, districts_path, out_path):
    provinces = [
        {"n": f["properties"]["sidonm"], "l": label(f["properties"]), "r": rings(f["geometry"])}
        for f in json.load(open(provinces_path, encoding="utf-8"))["features"]
    ]
    districts = [
        {"p": f["properties"]["sidonm"], "n": f["properties"]["sggnm"], "l": label(f["properties"]), "r": rings(f["geometry"])}
        for f in json.load(open(districts_path, encoding="utf-8"))["features"]
    ]
    data = {"source": SOURCE, "provinces": provinces, "districts": districts}
    with open(out_path, "w", encoding="utf-8") as out:
        json.dump(data, out, ensure_ascii=False, separators=(",", ":"))


if __name__ == "__main__":
    main(*sys.argv[1:4])
