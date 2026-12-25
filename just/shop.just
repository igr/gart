# recipes run from the repo root, not from just/
set working-directory := '..'

# what all recipes start with
lib := '''
    set -euo pipefail
    shopt -s nullglob
    api=https://api.fourthwall.com/open-api/v1.0
    # Enhanced Matte Paper Poster
    template=pro_15bc29bc8a324d449d
    prices='{"10\" x 10\"": 20, "12\" x 12\"": 24, "14\" x 14\"": 28, "16\" x 16\"": 32, "18\" x 18\"": 36}'
    # the api takes one margin for all sizes. this one is right for 18 inch and too high for the
    # rest: a print that misses the price step is too dear, never too cheap
    margin=23.5

    die() { echo "$*" >&2; exit 1; }

    # the login goes to curl on stdin, so ps never shows it
    secret() { security find-generic-password -s fourthwall-api "$@" 2>/dev/null; }
    esc() { sed 's/[\\"]/\\&/g'; }
    user="$(secret | sed -n 's/^ *"acct"<blob>="\(.*\)"$/\1/p')" || user=
    pass="$(secret -w)" || pass=
    [ -n "$user" ] && [ -n "$pass" ] || die "no login in the keychain, run: security add-generic-password -U -s fourthwall-api -a API_USERNAME -w"
    login="user = \"$(printf '%s' "$user" | esc):$(printf '%s' "$pass" | esc)\""

    # fw GET /path, fw POST /path '{json}' [more for curl]
    fw() {
        local args=(-X "$1")
        [ $# -lt 3 ] || args+=(-H 'Content-Type: application/json' --data-raw "$3" "${@:4}")
        printf '%s\n' "$login" | curl -sS --compressed --fail-with-body --max-time 240 -K - "${args[@]}" "$api$2"
    }
    # the same, but a no from the shop is the end
    ask() {
        local got
        got="$(fw "$@")" || die "fourthwall said no to $1 $2: $got"
        printf '%s' "$got"
    }

    # description.txt is the title, then the text. a blank line starts a new paragraph
    words() {
        jq -Rs 'def trim: gsub("^\\s+|\\s+$"; "");
            ltrimstr("\ufeff") | gsub("\r"; "") | trim | (split("\n")[0] // "") as $title
            | {title: ($title | trim), text: [.[($title | length):] | splits("\n\\s*\n") | gsub("\\s+"; " ") | trim | select(. != "")]}
        ' "$dir/description.txt"
    }

    # id, name and slug of all products, the hidden ones too
    shelf() {
        local page=0 pages=1 got
        while [ "$page" -lt "$pages" ]; do
            got="$(ask GET "/products?size=100&page=$page")" || return 1
            jq -c '.results[] | select(.access.type != "ARCHIVED") | {id, name, slug}' <<< "$got" || return 1
            pages="$(jq '.totalPages // 1' <<< "$got")" || return 1
            page=$((page + 1))
        done
    }
    # the product with this title, or nothing
    on_shelf() { shelf | jq -sc --arg title "$1" '[.[] | select((.name | ascii_downcase) == ($title | ascii_downcase))][0] // empty'; }
    # its id. fourthwall can finish a product after it gave an error, so this looks for 2 minutes
    look_for() {
        local found=
        for _ in {1..12}; do
            found="$(on_shelf "$1" | jq -r .id)" || found=
            [ -z "$found" ] || break
            sleep "${SHOP_WAIT:-10}"
        done
        echo "$found"
    }
    # the product with this id, or nothing when it is gone from the shop
    get_product() {
        local got
        got="$(fw GET "/products/$1")" || {
            grep -q OFFER_NOT_FOUND <<< "$got" || die "fourthwall said no to GET /products/$1: $got"
            return 0
        }
        jq -c 'select(.access.type != "ARCHIVED")' <<< "$got"
    }

    # shop.json is what we know of the product: id, title, url, collection. without an id the last try
    # got no answer, without a url it stopped before it was finished
    dir="output/print/$piece"
    card="$dir/shop.json"
    of_card() { jq -er ".$1 | strings" "$card" 2>/dev/null || die "$card is broken, it has no $1"; }

    # what the price tool of the mcp server takes
    price_call() {
        jq -nc --arg id "$1" --argjson prices "$prices" '{offerId: $id, groupBy: "SIZE", priceUpdates: ($prices | to_entries | map({attributeValue: .key, price: .value}))}'
    }
'''

_default:
    @just --list shop

# Uploads a square print and makes it a hidden product, then prints the input for the price tool. Stopped half way? Run it again, it goes on.
add piece collection='': (_make piece collection) (_finish piece)

_make piece collection:
    #!/usr/bin/env bash
    piece={{quote(piece)}}
    {{lib}}
    collection={{quote(collection)}}

    id=
    [ ! -f "$card" ] || id="$(of_card id)"
    if [ -n "$id" ]; then
        product="$(get_product "$id")"
        if [ -n "$product" ]; then
            url="$(of_card url)"
            [ -z "$url" ] || die "$piece is in the shop already: $(of_card title), $url"
            exit 0
        fi
        echo "the old product is gone from the shop, making a new one"
        rm "$card"
        id=
    fi

    # everything that can say no comes before the upload
    pngs=("$dir"/[0-9]*.png)
    [ ${#pngs[@]} -gt 0 ] || die "no print in $dir, run: just print"
    [ ${#pngs[@]} -eq 1 ] || die "more than one print in $dir: ${pngs[*]}"
    png="${pngs[0]}"
    read -r w h <<< "$(magick identify -ping -format '%w %h' "$png")"
    [ "$w" -eq "$h" ] || die "$png is $w x $h px, only square prints go this way"
    [ "$w" -ge 5400 ] || die "$png is $w px, 18 inch at 300 dpi needs 5400"
    [ -f "$dir/description.txt" ] || die "no $dir/description.txt: the title on line 1, then the text"
    words="$(words)"
    jq -e '.title != "" and .text != []' <<< "$words" > /dev/null || die "$dir/description.txt needs the title on line 1, then the text"
    title="$(jq -r .title <<< "$words")"
    if [ -z "$collection" ]; then
        sweep="work/sweeps/$piece-print.sweep"
        [ -f "$sweep" ] || die "no $sweep, so name the collection: just shop add $piece squares"
        module="$(sed -n 's/^[[:space:]]*module[[:space:]]*=[[:space:]]*\([^#[:space:]]*\).*/\1/p' "$sweep" | head -1)"
        collection=squares
        [ "$module" != arts:retro ] || collection=retro
    fi
    ask GET "/collections/$collection" > /dev/null
    keep() { jq -n --arg id "$1" --arg title "$title" --arg collection "$collection" '{id: $id, title: $title, url: "", collection: $collection}' > "$card"; }

    if [ -f "$card" ]; then
        echo "the last try got no answer, looking for its product"
        id="$(look_for "$(of_card title)")"
    fi
    if [ -z "$id" ]; then
        twin="$(on_shelf "$title")" || die "cannot read the products of the shop"
        [ -z "$twin" ] || die "the shop has this title already: $(jq -r '"\(.name), https://gart.work/products/\(.slug)"' <<< "$twin")"

        echo "uploading $png"
        bytes="$(wc -c < "$png" | tr -d ' ')"
        slot="$(ask POST /media/upload-url "$(jq -nc --arg name "$piece.png" --argjson size "$bytes" '{fileName: $name, contentType: "image/png", size: $size}')")"
        # this one goes to google, so no login here
        curl -sS --fail-with-body --max-time 240 -X PUT -H 'Content-Type: image/png' -H "x-goog-content-length-range: 0,$bytes" \
            --data-binary "@$png" "$(jq -r .uploadUrl <<< "$slot")" || die "the upload of $png failed"
        image="$(ask POST /media/images "$(jq -c --argjson w "$w" --argjson h "$h" '{fileUrl, width: $w, height: $h}' <<< "$slot")" | jq -r .id)"

        echo "making the product"
        body="$(jq -nc --argjson words "$words" --arg template "$template" --arg image "$image" --argjson prices "$prices" --argjson margin "$margin" '
            def html: gsub("&"; "&amp;") | gsub("<"; "&lt;") | gsub(">"; "&gt;");
            {type: "design", productTemplateId: $template, regions: [{region: "default", imageId: $image}],
            colors: ["Printed"], sizes: ($prices | keys_unsorted), name: $words.title,
            description: ($words.text | map("<p>\(html)</p>") | join("")), profitMargin: $margin, publishOnCreate: false}')"
        # from here on the product can be there, even if this script never hears of it
        keep ""
        answer="$(fw POST /products "$body" -w '\n%{http_code}')" || true
        status="${answer##*$'\n'}"
        answer="${answer%$'\n'*}"
        case "$status" in
            2??) id="$(jq -r '.productId // empty' <<< "$answer")" || id= ;;
            408) ;;
            4??)
                rm "$card"
                die "fourthwall did not make it ($status): $answer"
                ;;
        esac
        if [ -z "$id" ]; then
            echo "no clear answer (${status:-none}), looking for the product"
            id="$(look_for "$title")"
        fi
        [ -n "$id" ] || die "no product called $title after 2 minutes. look in the dashboard before you run this again"
    fi
    keep "$id"

_finish piece:
    #!/usr/bin/env bash
    piece={{quote(piece)}}
    {{lib}}
    id="$(of_card id)"
    collection="$(of_card collection)"
    product="$(get_product "$id")"
    [ -n "$product" ] || die "the shop does not show the new product yet, wait a bit and run it again"

    # fourthwall makes 14 for each size: 5 like on the products made by hand, 5 with the art on its
    # side, 4 on a wall. any other number means that this order is not sure any more
    bad=0
    counts="$(jq -r '[.variants[].images | length] | unique | map(tostring) | join(", ")' <<< "$product")"
    case "$counts" in
        5) ;;
        14)
            extra="$(jq -c '{imageUrls: ([.variants[].images[5:][].url] - [.variants[].images[:5][].url])}' <<< "$product")"
            ask DELETE "/products/$id/images" "$extra" > /dev/null
            echo "removed $(jq '.imageUrls | length' <<< "$extra") pictures, 5 stay for each size"
            ;;
        *)
            echo "the sizes have $counts pictures, not 14, so removed none. they can come late: run it again in a minute" >&2
            bad=1
            ;;
    esac

    before="$(ask GET "/collections/$collection")"
    if ! jq -e --arg id "$id" '.offerIds | index($id)' <<< "$before" > /dev/null; then
        # this call replaces the whole list. what counts is the list after it, not what it answers
        all="$(jq -c --arg id "$id" '{offerIds: (.offerIds + [$id])}' <<< "$before")"
        answer="$(fw PUT "/collections/$(jq -r .id <<< "$before")/products" "$all")" || echo "$answer" >&2
        after="$(fw GET "/collections/$collection")" || after='{}'
        lost="$(jq -nr --argjson all "$all" --argjson after "$after" '$all.offerIds - ($after.offerIds // []) | join(" ")')"
        [ -z "$lost" ] || die "$collection has no $lost now. the list before: $(jq -c .offerIds <<< "$before")"
        echo "added to $collection"
    fi

    url="https://gart.work/products/$(jq -r .slug <<< "$product")"
    echo "$(jq -r '"\(.name), \(.access.type)"' <<< "$product"): $url"
    if [ $bad -eq 0 ]; then
        jq --arg url "$url" '.url = $url' "$card" > "$card.new"
        mv "$card.new" "$card"
    fi
    echo "the prices are not right yet. for the price tool:"
    price_call "$id"
    exit $bad

# Reads a product back and compares it with what it must be. Its pictures go to output/verify/<piece>/shop.png.
check piece:
    #!/usr/bin/env bash
    piece={{quote(piece)}}
    {{lib}}
    [ -f "$card" ] || die "$piece is not in the shop yet, run: just shop add $piece"
    id="$(of_card id)"
    [ -n "$id" ] || die "the last try of $piece got no answer, run: just shop add $piece"
    product="$(get_product "$id")"
    [ -n "$product" ] || die "$(of_card title) is gone from the shop. just shop add $piece makes a new one"
    collection="$(of_card collection)"
    offers="$(ask GET "/collections/$collection" | jq -c .offerIds)"
    if [ -f "$dir/description.txt" ]; then words="$(words)"; else words="$(jq '{title, text: []}' "$card")"; fi
    report="$(jq -r --argjson words "$words" --argjson offers "$offers" --arg collection "$collection" --argjson prices "$prices" '
        def plain: gsub("</p>|<br */?>"; " ") | gsub("<[^>]*>"; "") | gsub("&nbsp;"; " ") | gsub("&quot;"; "\"")
            | gsub("&#39;|&#x27;|&apos;"; "\u0027") | gsub("&lt;"; "<") | gsub("&gt;"; ">") | gsub("&amp;"; "&")
            | gsub("\\s+"; " ") | gsub("^ | $"; "");
        def money: to_entries | sort_by(.key) | map("\(.key) $\(.value * 1)") | join(", ");
        def line($what; $is; $must): if $is == $must then "ok     \($what): \($is)" else "WRONG  \($what): \($is)\n       must be: \($must)" end;
        .id as $id
        | (.variants | map({key: .attributes.size.name, value: .unitPrice.value}) | from_entries) as $now
        | line("title"; .name; $words.title),
          line("text"; .description // "" | plain; if $words.text == [] then "a text, and there is none in description.txt" else $words.text | join(" ") end),
          line("sizes"; $now | keys | join(", "); $prices | keys | join(", ")),
          line("prices"; $now | money; $prices | money),
          line("pictures"; [.variants[].images | length] | unique | map(tostring) | join(", "); "5"),
          line("collection"; if $offers | index($id) then $collection else "not in it" end; $collection),
          "       \(.access.type): https://gart.work/products/\(.slug)"
    ' <<< "$product")"
    echo "$report"
    if grep -q '^WRONG  prices' <<< "$report"; then
        echo "for the price tool:"
        price_call "$id"
    fi

    tmp="$(mktemp -d)"
    trap 'rm -rf "$tmp"' EXIT
    n=10
    while read -r picture; do
        curl -sS --max-time 60 -o "$tmp/$n" "$picture" &
        n=$((n + 1))
    done < <(jq -r '.variants[0].images[].url' <<< "$product")
    wait
    mkdir -p "output/verify/$piece"
    magick montage "$tmp"/* -tile 5x -geometry 400x+6+6 "output/verify/$piece/shop.png"
    echo "pictures: output/verify/$piece/shop.png"
    ! grep -q '^WRONG' <<< "$report"
