"""Creates app/src/main/assets/places.tsv and regions.tsv: the names of towns, regions and countries.

python make_places.py FOLDER
FOLDER has cities5000.zip, alternateNamesV2.zip, admin1CodesASCII.txt and countryInfo.txt of
https://download.geonames.org/export/dump (GeoNames, CC BY 4.0)
"""
import io
import os
import sys
import zipfile

ASSETS = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets')
# the languages of the app: only these names can be searched, together with the official name
LANGUAGES = {'en', 'ar', 'de', 'es', 'fr', 'he', 'hi', 'it', 'ja', 'nl', 'pl', 'pt', 'ro', 'ru', 'tr', 'uk', 'zh'}
# smaller towns have only their official name, so that the file stays small
MIN_PEOPLE_FOR_OTHER_NAMES = 15000
# districts of a town, and towns that no longer exist: the town is the better name for a photo
NOT_A_TOWN = {'PPLX', 'PPLQ', 'PPLH', 'PPLW', 'PPLCH'}


def lines(folder, name, member=None):
    path = os.path.join(folder, name)
    if member is None:
        with open(path, encoding='utf-8') as f:
            yield from (line.rstrip('\n').split('\t') for line in f)
    else:
        with zipfile.ZipFile(path) as z, z.open(member) as f:
            yield from (line.rstrip('\n').split('\t') for line in io.TextIOWrapper(f, 'utf-8', newline='\n'))


def bounds(points):
    """south, west, north, east without the outermost 2 percent, i.e. far away islands"""
    result = []
    for values in (sorted(p[0] for p in points), sorted(p[1] for p in points)):
        skip = len(values) // 50
        result.append((values[skip], values[len(values) - 1 - skip]))
    return [result[0][0], result[1][0], result[0][1], result[1][1]]


def main(folder):
    towns = []
    for f in lines(folder, 'cities5000.zip', 'cities5000.txt'):
        if f[7] in NOT_A_TOWN:
            continue
        towns.append({'id': f[0], 'name': f[1], 'ascii': f[2], 'lat': float(f[4]), 'lon': float(f[5]),
                      'country': f[8], 'region': f[10], 'people': int(f[14] or 0)})
    regions = {f[0]: {'id': f[3], 'name': f[1], 'ascii': f[2]} for f in lines(folder, 'admin1CodesASCII.txt')}
    countries = {f[0]: {'id': f[16], 'name': f[4], 'ascii': f[4]}
                 for f in lines(folder, 'countryInfo.txt') if not f[0].startswith('#')}

    wanted = {t['id'] for t in towns if t['people'] >= MIN_PEOPLE_FOR_OTHER_NAMES}
    wanted.update(r['id'] for r in list(regions.values()) + list(countries.values()))
    names = {}
    for f in lines(folder, 'alternateNamesV2.zip', 'alternateNamesV2.txt'):
        # f[6], f[7]: colloquial, historic
        if f[1] in wanted and f[2] in LANGUAGES and not f[6] and not f[7] and '|' not in f[3]:
            names.setdefault(f[1], {})[f[3]] = None

    def other_names(place):
        return '|'.join(n for n in names.get(place['id'], {}) if n not in (place['name'], place['ascii']))

    def ascii_name(place):
        return place['ascii'] if place['ascii'] != place['name'] else ''

    with open(os.path.join(ASSETS, 'places.tsv'), 'w', encoding='utf-8', newline='\n') as out:
        out.write('# Places with more than 5000 people. Source: GeoNames (geonames.org), CC BY 4.0. '
                  'lat, lon, country, name, ascii name, people, region, other names\n')
        for t in sorted(towns, key=lambda t: (round(t['lat'], 3), t['name'])):
            fields = ['%.3f' % t['lat'], '%.3f' % t['lon'], t['country'], t['name'], ascii_name(t),
                      str(t['people']), t['region'], other_names(t)]
            out.write('\t'.join(fields).rstrip('\t') + '\n')

    points = {}
    for t in towns:
        for code in (t['country'], t['country'] + '.' + t['region']):
            points.setdefault(code, []).append((t['lat'], t['lon'], t['people']))
    with open(os.path.join(ASSETS, 'regions.tsv'), 'w', encoding='utf-8', newline='\n') as out:
        out.write('# Countries and regions, their size comes from their towns. Source: GeoNames (geonames.org), '
                  'CC BY 4.0. code, south, west, north, east, people, name, ascii name, other names\n')
        for code, place in sorted(list(countries.items()) + list(regions.items())):
            if code in points:
                fields = [code] + ['%.2f' % x for x in bounds(points[code])]
                fields += [str(sum(p[2] for p in points[code])), place['name'], ascii_name(place), other_names(place)]
                out.write('\t'.join(fields).rstrip('\t') + '\n')


if __name__ == '__main__':
    main(sys.argv[1])
