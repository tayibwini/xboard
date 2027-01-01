#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Creates app/src/main/assets/dicts/main_id.dict

Usage: pip install wordfreq; tools/indonesian_dictionary.py main_id__experimental.dict output.dict
Input: https://codeberg.org/Helium314/aosp-dictionaries (CC BY 4.0), frequencies of added words: wordfreq (CC BY-SA 4.0)
"""
import collections
import math
import re
import statistics
import sys

import wordfreq

sys.setrecursionlimit(10000)
OUT_VERSION = "19"

# joined preposition is a spelling mistake, e.g. disini instead of di sini
PLACES = """sini sana situ mana atas bawah dalam luar depan belakang samping tengah antara sekitar rumah tempat bidang seluruh
setiap dunia sisi sebelah hadapan jalan lapangan kantor kelas sebuah tangan saat kala masa bagian arah jaringan kota desa
sekolah pasar negara indonesia""".split()
NOT_JOINED = {"keluar", "keluarnya", "keluarlah", "keluarpun", "kebagian", "dikala"}

# foreign words and fragments in wordfreq that are not useful for Indonesian
SKIP = set("""kerana bahawa mahu rakan minit rahsia sebahagian jom saia hyun hyung hyuk yoon choi joon hoon seung baek jeong kyung
kyuhyun sehun chun xiao hwan jang feng liu chen zhang wang jing yeon ahjussi ahjumma oppa eonni unnie noona nuna hyo tiens zenfone
xperia katniss zuko kakashi bokep ketidak meng menyia nyiakan siakan tida ngan yang-ada lainya memilki yag yng ngak menunjukan
tunjukan memasukan customernya xxxx https aaah aaaa srg stmik naoki minna morata chika shui maximus peninggi payudaranya frase
soeharto soekarno puteri putera puteranya isteri sekertaris prilaku perduli berfikir fikir terfikir mesjid jendral mahluk kwalitas
menyebrang bertanggungjawab berterimakasih orangtuaku akbp sintang usu""".split())

# short words are often fragments, so they are listed here
SHORT = """yg gak ga ya yah ok hp tv pt sd smp sma smk tk ri tni dpr dki kpk kpu pbb uu jl rp wib wita dll dgn utk krn tdk sdh blm jg
gw lo lu loe org sbg spt tsb ttg jgn klo tp dr pd bs bbm bri bca bni pln atm ktp sim stnk npwp bpjs umr phk rt rw hrd wfh bgt udh
aja kyk km kg cm mm nya sy aku mau kak bro sis mas bu pak om tuh nih deh sih kok lho loh nah wah hah heh hmm hm oh eh ah ih uh duh
cie gue sm lg ak ama mie php ceo cs wa ig fb yt pc gpu hr it ai ui ugm itb ipb uin unj krl mrt lrt tps tki ukm osis rsud
""".split()

# English words that are common in Indonesian text, other English words belong to the English dictionary
LOANWORDS = """online offline internet website web game games google youtube facebook twitter instagram whatsapp tiktok download upload
link chat email update review event admin member group grup file folder password login logout posting post share shared like follow
followers story feed reels live streaming video smartphone android iphone laptop keyboard mouse server database software hardware
update upgrade install error bug fix test testing project deadline meeting zoom call voice note screenshot print scan copy paste
save edit delete design layout template font slide deck budget invoice marketing branding brand campaign content creator copywriting
caption brief briefing feedback report progress planning timeline schedule weekly daily team partner client customer user feature
launching launch workshop webinar training coach mentor internship freelance startup owner founder manager staff supervisor
director office wifi charger powerbank voucher promo discount sale cash cashback checkout delivery order cancel refund transfer
shopping mall cafe coffee food drink snack dessert pizza burger weekend holiday travel traveling trip tour booking check hotel
style fashion outfit makeup skincare gym workout jogging running mood happy sad stress healing sorry thanks please okay okey yes no
hello hallo hai bye good nice best cool wow love baby bestie crush gebetan couple party birthday music playlist song cover band
movie series season episode trailer podcast channel subscribe vlog blog influencer netizen viral trending hoax public private
official original ready stock size free full single double premium basic smart simple special mobile driver bike car parkir
support request response link cloud data center machine learning tools app apps dark mode light ads traffic engagement reach
insight analytics dashboard spreadsheet slide google drive maps play store gadget case cover sticker emoji meme typo spam block
mute unfollow profile status photo selfie camera lifestyle background passion insecure overthinking toxic random literally
basically anyway plus minus max min bonus extra outdoor indoor""".split()

# names that are lowercase or missing in the sources
CAPITALIZED = """Indonesia Jakarta Bandung Surabaya Semarang Yogyakarta Jogja Medan Makassar Palembang Denpasar Bali Lombok Mataram Kupang
Depok Bekasi Bogor Tangerang Serpong Cikarang Karawang Purwakarta Sukabumi Cianjur Cirebon Tasikmalaya Garut Ciamis Banten Serang
Cilegon Malang Sidoarjo Gresik Mojokerto Jombang Kediri Madiun Ponorogo Blitar Tulungagung Probolinggo Pasuruan Jember Banyuwangi
Bojonegoro Lamongan Tuban Madura Bangkalan Sumenep Solo Surakarta Sleman Bantul Klaten Magelang Purwokerto Cilacap Banyumas
Kebumen Wonosobo Temanggung Boyolali Salatiga Kudus Jepara Demak Pekalongan Tegal Brebes Aceh Padang Pekanbaru Riau Jambi Bengkulu
Lampung Batam Bangka Belitung Pontianak Banjarmasin Balikpapan Samarinda Palangkaraya Tarakan Bontang Manado Gorontalo Palu Kendari
Ambon Ternate Papua Jayapura Merauke Sorong Sumatera Sumatra Jawa Kalimantan Sulawesi Maluku Nusantara Kemayoran Menteng Kuningan
Sudirman Thamrin Senayan Kemang Cilandak Cempaka Tebet Blok Salemba Senen Gambir Cikini Manggarai Jabodetabek Borobudur Prambanan
Malioboro Bromo Merapi Toba Singapura Malaysia Thailand Vietnam Filipina Myanmar Kamboja Jepang Korea Tiongkok India Arab Palestina
Israel Mesir Turki Inggris Belanda Jerman Prancis Italia Spanyol Portugal Rusia Ukraina Amerika Kanada Australia Eropa Asia Afrika
London Paris Tokyo Seoul Madinah Mekkah Yerusalem Moskow Hongkong Senin Selasa Rabu Kamis Jumat Sabtu Minggu Ramadhan Idulfitri
Iduladha Natal Jokowi Prabowo Anies Ganjar Gibran Megawati Habibie Baswedan Subianto Widodo Yudhoyono Ahmad Muhammad Abdullah Agus
Andi Budi Dewi Dian Eko Fajar Fitri Hendra Indah Iwan Lestari Nurul Rahmat Ratna Reza Ridwan Rina Rizky Santoso Sari Siti Sri Susanto
Wahyu Wati Yanti Yusuf Aisyah Hidayat Pratama Saputra Kusuma Wijaya Gojek Tokopedia Shopee Grab Traveloka Bukalapak Telkomsel Indosat
Pertamina Indomaret Alfamart Transjakarta Pramuka Pancasila Garuda""".split()
# these are also normal words, so the lowercase word is kept
ALSO_LOWERCASE = set("medan budi rahmat minggu rabu garut solo padang palu malang tuban kudus serang blok indah sari dewi lestari fajar cempaka kuningan natal wahyu garuda pramuka bangka tegal menteng kamis agus saputra grab ganjar gambir demak merapi".split())

# informal words that are missing or rare in the sources, with frequency
INFORMAL = {140: "udah gak nggak dulu yg tapi gimana gitu gini", 125: "udh ga aja kalo klo bgt makasih ngga tuh pengen kayak kayaknya emang",
    115: "kyk gmn knp brp skrg skrng blm sdh jgn krn utk dgn tdk jg tp dr org bnyk bs lg msh bsk kmrn hrs trs ttp dpt dlm sblm stlh smpe mksd ak"
         " wkwk wkwkwk haha hehe hahaha hehehe gapapa gpp ntar nanti mager gabut ngomong ngerti nonton ngobrol nunggu nanya nyoba nyari ngasih ngapain"
         " beneran barusan temen sampe pake bener bikin dapet nemu kebanyakan gede",
    100: "baper santuy anjay bokap nyokap mulu doang kepo lebay alay jomblo nongkrong curhat galau gercep japri kudet mantul bucin gemes"
         " ngakak ngantuk nyesel nyambung ngajak ngebut ngurus ngumpul ngopi nyebelin nyaman kebetulan kecilin gedein benerin balikin kirimin bikinin"
         " bayarin tungguin liatin liat ngeliat keliatan kepencet ketinggalan kelupaan lupain cobain ngecek cek dicek dibikin dipake disetting settingan"
         " aplikasinya sayang bebeb beb yuk ayok gaskeun gas sabi bosen capek cape pusing laper ngidam jajan nitip ongkir cod"
         " sndiri bgmn hbs abis tgl jkt bdg sby otw btw fyi asap dm pap"}

# possibly offensive, hidden if the user wants this. Names of animals are not included
OFFENSIVE = """bangsat bajingan kontol memek goblok tolol pelacur lonte bego perek ngentot entot jancok jancuk kampret brengsek keparat
sundal bencong banci pepek titit itil jembut pukimak bangke budug sontoloyo ngewe ngocok toket pantek dancuk""".split()


def read(path):
    """returns {word: (frequency, offensive)} and {word: [(next word, 0..15)]} for a binary dictionary (format 2 or 202)"""
    data = open(path, "rb").read()
    words, by_position, links = {}, {}, []

    def character(p):
        return (data[p], p + 1) if data[p] >= 0x20 else (int.from_bytes(data[p:p + 3], "big"), p + 3)

    stack = [(int.from_bytes(data[8:12], "big"), "")]
    while stack:
        p, prefix = stack.pop()
        count = data[p]
        p += 1
        if count & 0x80:
            count = (count & 0x7f) << 8 | data[p]
            p += 1
        for _ in range(count):
            start, flags, word = p, data[p], prefix
            p += 1
            c, p = character(p)
            word += chr(c)
            if flags & 0x20:
                while data[p] != 0x1f:
                    c, p = character(p)
                    word += chr(c)
                p += 1
            if flags & 0x10:
                words[word] = (data[p], bool(flags & 1))
                by_position[start] = word
                p += 1
            size = flags >> 6
            if size:
                stack.append((p + int.from_bytes(data[p:p + size], "big"), word))
                p += size
            if flags & 8:
                p += int.from_bytes(data[p:p + 2], "big")
            more = flags & 4
            while more:
                a = data[p]
                p += 1
                size = a >> 4 & 3
                offset = int.from_bytes(data[p:p + size], "big")
                links.append((word, p - offset if a & 0x40 else p + offset, a & 15))
                p += size
                more = a & 0x80
    next_words = collections.defaultdict(list)
    for word, target, frequency in links:
        next_words[word].append((by_position[target], frequency))
    return words, next_words


def write(words, bigrams, header, version=202):
    """words: {word: (frequency 1..255, offensive)}, bigrams: {word: [(next word, 0..15)]}, header: {key: value}"""
    class N: __slots__=('chars','word','kids','addr','size','csize','arr')
    def build(items, depth):
        arr=[]; i=0
        while i<len(items):
            c=items[i][depth]; j=i
            while j<len(items) and items[j][depth]==c: j+=1
            g=items[i:j]; d=depth+1
            while len(g[0])>d and all(w[d]==g[0][d] for w in (g[0],g[-1])): d+=1
            n=N(); n.chars=g[0][depth:d]; n.word=None; n.addr=0; n.csize=0; n.arr=None
            if len(g[0])==d: n.word=g[0]; g=g[1:]
            n.kids=build(g,d) if g else None
            arr.append(n); i=j
        return arr
    root=build(sorted(words),0)
    arrays=[]; order=[]
    def flat(a):
        arrays.append(a)
        for n in a:
            if n.kids: flat(n.kids)
    flat(root)
    node={n.word:n for a in arrays for n in a if n.word is not None}
    arrpos={}
    clen=lambda s: sum(1 if 0x20<=ord(c)<=0xff else 3 for c in s)
    nb=lambda o: 1 if o<=0xff else 2 if o<=0xffff else 3
    bsize={}
    for a in arrays:
        for n in a: n.csize=3 if n.kids else 0
    for w,l in bigrams.items(): bsize[w]=[3]*len(l)
    def layout():
        p=H
        for a in arrays:
            arrpos[id(a)]=p; p+=1 if len(a)<0x80 else 2
            for n in a:
                n.addr=p
                p+=1+clen(n.chars)+(1 if len(n.chars)>1 else 0)+(1 if n.word is not None else 0)
                n.size=p; p+=n.csize
                for k in bsize.get(n.word,()) if n.word is not None else (): p+=1+k
        return p
    attrs=b''.join(k.encode()+b'\x1f'+v.encode()+b'\x1f' for k,v in header.items()); H=12+len(attrs)
    while 1:
        end=layout(); ch=False
        for a in arrays:
            for n in a:
                if n.kids:
                    s=nb(arrpos[id(n.kids)]-n.size)
                    if s<n.csize: n.csize=s; ch=True
                if n.word in bsize:
                    p=n.size+n.csize
                    for i,(t,_) in enumerate(bigrams[n.word]):
                        s=nb(abs(node[t].addr-(p+1))); p+=1+bsize[n.word][i]
                        if s<bsize[n.word][i]: bsize[n.word][i]=s; ch=True
        if not ch: break
    out=bytearray(b'\x9b\xc1\x3a\xfe'+version.to_bytes(2,'big')+b'\0\0'+H.to_bytes(4,'big')+attrs)
    def chars(s):
        for c in s:
            o=ord(c); out.extend(bytes([o]) if 0x20<=o<=0xff else o.to_bytes(3,'big'))
    for a in arrays:
        assert len(out)==arrpos[id(a)]
        out.extend(bytes([len(a)]) if len(a)<0x80 else (len(a)|0x8000).to_bytes(2,'big'))
        for n in a:
            assert len(out)==n.addr
            f=n.csize<<6|(0x20 if len(n.chars)>1 else 0)
            l=bigrams.get(n.word) if n.word is not None else None
            if n.word is not None: f|=0x10|(1 if words[n.word][1] else 0)
            if l: f|=4
            out.append(f); chars(n.chars)
            if len(n.chars)>1: out.append(0x1f)
            if n.word is not None: out.append(words[n.word][0])
            if n.kids: out.extend((arrpos[id(n.kids)]-n.size).to_bytes(n.csize,'big'))
            for i,(t,q) in enumerate(l or ()):
                k=bsize[n.word][i]; o=node[t].addr-(len(out)+1)
                out.append((0x80 if i<len(l)-1 else 0)|(0x40 if o<0 else 0)|k<<4|q); out.extend(abs(o).to_bytes(k,'big'))
    assert len(out)==end
    return bytes(out)


def joined_preposition(word):
    base = re.sub("(nya|lah|pun)$", "", word)
    return word not in NOT_JOINED and any(x[:2] in ("di", "ke") and x[2:] in PLACES for x in (word, base))


def related(word):
    """whether the parts of a word with hyphen have something in common, e.g. teman-temannya"""
    first, second = word.lower().split("-", 1)
    return any(first[i:i + 3] in second for i in range(max(1, len(first) - 2)))


def keep(word, frequency, zipf):
    if joined_preposition(word) or word in SKIP or re.search("[a-z](Nya|Mu|Ku)$", word):
        return False
    if re.search("-(Nya|Mu|Ku)$", word):
        return frequency >= 40
    if "-" in word and not related(word) and frequency < 40:
        return False
    if frequency > 1 or word.lower() in zipf:
        return True
    # words that were not found in any text: most are automatically created, only keep plain words that are unlikely typos
    return bool(re.fullmatch("[a-z]{6,}", word)) and not re.search("(nya|ku|mu|kah|lah|pun|kan|an|i)$", word) \
        and not re.match("(me|di|ber|ter|pe|ke|se|ku|kau|be|te)", word)


def main(source, target):
    words, next_words = read(source)
    zipf = {w: math.log10(f * 1e9) for w, f in wordfreq.get_frequency_dict("id", "best").items()}
    english = wordfreq.get_frequency_dict("en", "small")

    # the dictionary uses a different scale, get it from words in both sources
    bins = collections.defaultdict(list)
    for word, (frequency, _) in words.items():
        if frequency > 1 and word in zipf: bins[round(zipf[word] * 5)].append(frequency)
    scale = {b: statistics.median(l) for b, l in bins.items() if len(l) > 20}

    def frequency_for(word, default):
        if word not in zipf: return default
        b = min(max(round(zipf[word] * 5), min(scale)), max(scale))
        return int(scale[b])

    result = {w: f for w, (f, _) in words.items() if keep(w, f, zipf)}
    print("kept", len(result), "of", len(words))
    known = {w.lower() for w in result}

    def add(word, frequency):
        result[word] = max(result.get(word, 0), frequency)
        known.add(word.lower())

    for word, z in zipf.items():
        if z >= 3.3 and word not in known and word not in english and re.fullmatch("[a-z]{4,}", word) \
                and word not in SKIP and not joined_preposition(word) and not re.search(r"(.)\1\1|(ha|he|wk){2}", word):
            add(word, frequency_for(word, 0))
    for word in SHORT + LOANWORDS:
        if word not in known: add(word, frequency_for(word, 70))
    for frequency, informal in INFORMAL.items():
        for word in informal.split(): add(word, max(frequency_for(word, 0), frequency))
    renamed = {}
    for word in CAPITALIZED:
        lower = word.lower()
        add(word, max(result.get(lower, 0), frequency_for(lower, 70)))
        if lower not in ALSO_LOWERCASE and result.pop(lower, None): renamed[lower] = word
    print("result", len(result))

    links = {}
    for word, l in next_words.items():
        word = renamed.get(word, word)
        l = [(renamed.get(w, w), f) for w, f in l]
        l = [(w, f) for w, f in l if w in result]
        if word in result and l and word not in links: links[word] = l
    print("next words", sum(map(len, links.values())))

    header = {"date": "1798761600", "dictionary": "main:id", "description": "Indonesian, cleaned for Xboard", "locale": "id", "version": OUT_VERSION}
    content = {w: (f, w.lower() in OFFENSIVE) for w, f in result.items()}
    data = write(content, links, header)
    open(target, "wb").write(data)
    assert read(target) == (content, links)
    print("bytes", len(data))


if __name__ == "__main__":
    main(*sys.argv[1:])
