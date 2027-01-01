#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Creates app/src/main/assets/dicts/main_id.dict

Usage: pip install wordfreq spylls; tools/indonesian_dictionary.py main_id__experimental.dict path/to/hunspell/id_ID output.dict
Standard spelling has priority: other spellings are not words, but have the standard spelling as correction (see CORRECTIONS).
Input: https://codeberg.org/Helium314/aosp-dictionaries (CC BY 4.0), frequencies of added words: wordfreq (CC BY-SA 4.0)
Reference for plain words: id_ID of https://github.com/LibreOffice/dictionaries (hunspell-id, LGPL 3.0)
"""
import collections
import math
import re
import statistics
import sys

import spylls.hunspell
import wordfreq

sys.setrecursionlimit(10000)
OUT_VERSION = "19"

# joined preposition is a spelling mistake, e.g. disini instead of di sini
PLACES_DI = """sini sana situ mana atas bawah dalam luar depan belakang samping tengah antara sekitar sekeliling rumah tempat bidang
seluruh setiap dunia sisi sebelah hadapan jalan lapangan kantor kelas sebuah tangan saat masa bagian kota desa sekolah pasar
pinggir muka mata negara indonesia""".split()
PLACES_KE = """sini sana situ mana atas bawah dalam depan belakang samping tengah rumah tempat arah jalan kantor kelas kota desa sekolah
pasar pinggir dunia indonesia""".split()

# other spelling: standard spelling (KBBI / EYD), _ is a space. Forms with -nya, -ku, -mu, -lah, -kah and -pun are added automatically.
# Religious terms (sholat, ustadz, Ramadhan, ...) are not here on purpose, both spellings are accepted.
CORRECTIONS = dict(x.split(":") for x in """
aktifitas:aktivitas aktifis:aktivis aktip:aktif analisa:analisis menganalisa:menganalisis dianalisa:dianalisis antri:antre
antrian:antrean mengantri:mengantre apotik:apotek atlit:atlet atmosfir:atmosfer azas:asas azasi:asasi bathin:batin blanko:blangko
cabe:cabai cidera:cedera cinderamata:cendera_mata coklat:cokelat dasyat:dahsyat detil:detail deterjen:detergen diagnosa:diagnosis
difinisi:definisi disain:desain mendisain:mendesain dollar:dolar efektifitas:efektivitas kreatifitas:kreativitas
produktifitas:produktivitas sportifitas:sportivitas selektifitas:selektivitas sensitifitas:sensitivitas obyektifitas:objektivitas
ekslusif:eksklusif exclusive:eksklusif eksport:ekspor ekspress:ekspres ekstrim:ekstrem elit:elite faham:paham difahami:dipahami
fikir:pikir fikiran:pikiran berfikir:berpikir terfikir:terpikir difikirkan:dipikirkan frekwensi:frekuensi frustasi:frustrasi
gubug:gubuk hakekat:hakikat handal:andal hapal:hafal menghapal:menghafal hektar:hektare hembusan:embusan himbau:imbau
himbauan:imbauan menghimbau:mengimbau dihimbau:diimbau hipotesa:hipotesis hirarki:hierarki hisap:isap menghisap:mengisap
dihisap:diisap hutang:utang berhutang:berutang ijasah:ijazah ijin:izin mengijinkan:mengizinkan diijinkan:diizinkan perijinan:perizinan
iklas:ikhlas indera:indra intropeksi:introspeksi isteri:istri jadual:jadwal jaman:zaman jenasah:jenazah jendral:jenderal
kadaluarsa:kedaluwarsa kadaluwarsa:kedaluwarsa kaos:kaus karir:karier berkarir:berkarier karna:karena katagori:kategori
kharisma:karisma komplek:kompleks komplit:komplet konkrit:konkret kongkrit:konkret kongkret:konkret konsekwen:konsekuen
konsekwensi:konsekuensi kuatir:khawatir kuisioner:kuesioner kwalitas:kualitas kwitansi:kuitansi lembab:lembap kelembaban:kelembapan
lobang:lubang mahluk:makhluk makluk:makhluk mandeg:mandek mangkok:mangkuk masal:massal memperdulikan:memedulikan
mempedulikan:memedulikan mempengaruhi:memengaruhi mempesona:memesona mengenyampingkan:mengesampingkan mengkilap:mengilap
mengkombinasikan:mengombinasikan mengkategorikan:mengategorikan mengkomunikasikan:mengomunikasikan mengkonfirmasi:mengonfirmasi
mengkonsumsi:mengonsumsi mengkonversi:mengonversi mengkoordinasikan:mengoordinasikan mengkoordinir:mengoordinasi
mensosialisasikan:menyosialisasikan mensukseskan:menyukseskan mensuplai:menyuplai mentaati:menaati menterjemahkan:menerjemahkan
mentertawakan:menertawakan mentolerir:menoleransi mentri:menteri menyolok:mencolok menyebrang:menyeberang merk:merek merubah:mengubah
dirubah:diubah mesjid:masjid metoda:metode milyar:miliar milyaran:miliaran motifasi:motivasi nafas:napas bernafas:bernapas
pernafasan:pernapasan nampak:tampak nampaknya:tampaknya nasehat:nasihat menasehati:menasihati penasehat:penasihat negri:negeri
nomer:nomor obyek:objek obyektif:objektif subyek:subjek subyektif:subjektif orisinil:orisinal paska:pasca pasport:paspor
berpergian:bepergian pengrusakan:perusakan perduli:peduli personil:personel piranti:peranti pondasi:fondasi
praktek:praktik mempraktekkan:mempraktikkan prilaku:perilaku propinsi:provinsi prosentase:persentase putera:putra puteri:putri
rapih:rapi rejeki:rezeki relijius:religius resiko:risiko beresiko:berisiko respon:respons merespon:merespons saklar:sakelar
samudera:samudra seksama:saksama sekedar:sekadar sekertaris:sekretaris sekring:sekering silahkan:silakan sintesa:sintesis
sistim:sistem shampo:sampo slalu:selalu smua:semua sodara:saudara sprei:seprai seprei:seprai standarisasi:standardisasi stress:stres
sukur:syukur supir:sopir survey:survei sutera:sutra syaraf:saraf tahta:takhta tauladan:teladan taxi:taksi tehnik:teknik tehnis:teknis
tehnologi:teknologi telor:telur telpon:telepon telfon:telepon menelpon:menelepon ditelpon:ditelepon tentram:tenteram
ketentraman:ketenteraman teoritis:teoretis terlanjur:telanjur terlantar:telantar trampil:terampil ketrampilan:keterampilan
trilyun:triliun trotoir:trotoar urin:urine varitas:varietas vidio:video villa:vila ambulan:ambulans akte:akta aksesoris:aksesori
asesoris:aksesori menunjukan:menunjukkan tunjukan:tunjukkan ditunjukan:ditunjukkan memasukan:memasukkan dimasukan:dimasukkan
menaklukan:menaklukkan menganggu:mengganggu menggangu:mengganggu memilki:memiliki lainya:lainnya yag:yang yng:yang tida:tidak
insyallah:insyaallah inshaallah:insyaallah alloh:Allah nopember:November pebruari:Februari perancis:Prancis makasar:Makassar
hongkong:Hong_Kong jogjakarta:Yogyakarta trimakasih:terima_kasih terimakasih:terima_kasih berterimakasih:berterima_kasih
kerjasama:kerja_sama bekerjasama:bekerja_sama orangtua:orang_tua tandatangan:tanda_tangan sepakbola:sepak_bola ibukota:ibu_kota
walikota:wali_kota batubara:batu_bara bertanggungjawab:bertanggung_jawab tanggungjawab:tanggung_jawab beritahu:beri_tahu
memberitahu:memberi_tahu diberitahu:diberi_tahu ujicoba:uji_coba darimana:dari_mana barangsiapa:barang_siapa apapun:apa_pun
siapapun:siapa_pun kapanpun:kapan_pun manapun:mana_pun dimanapun:di_mana_pun kemanapun:ke_mana_pun 
itupun:itu_pun inipun:ini_pun akupun:aku_pun satupun:satu_pun sedikitpun:sedikit_pun seorangpun:seorang_pun begitupun:begitu_pun
diapun:dia_pun sayapun:saya_pun kitapun:kita_pun merekapun:mereka_pun kamipun:kami_pun
""".split())
CORRECTIONS = {w: t.replace("_", " ") for w, t in CORRECTIONS.items() if w != t}

# foreign words and fragments in wordfreq that are not useful for Indonesian
SKIP = set("""kerana bahawa mahu rakan minit rahsia sebahagian jom saia hyun hyung hyuk yoon choi joon hoon seung baek jeong kyung
kyuhyun sehun chun xiao hwan jang feng liu chen zhang wang jing yeon ahjussi ahjumma oppa eonni unnie noona nuna hyo tiens zenfone
xperia katniss zuko kakashi bokep ketidak meng menyia nyiakan siakan tida ngan yang-ada lainya memilki yag yng ngak menunjukan
tunjukan memasukan customernya xxxx https aaah aaaa srg stmik naoki minna morata chika shui maximus peninggi payudaranya frase
soeharto soekarno puteri putera puteranya isteri sekertaris prilaku perduli berfikir fikir terfikir mesjid jendral mahluk kwalitas
menyebrang bertanggungjawab berterimakasih orangtuaku akbp sintang usu""".split())

# short words are often fragments, so they are listed here
SHORT = """yg gak ga ya yah ok jl dll dgn utk krn tdk sdh blm jg
gw lo lu loe org sbg spt tsb ttg jgn klo tp dr pd bs wfh bgt udh
aja kyk km kg cm mm nya sy aku mau kak bro sis mas bu pak om tuh nih deh sih kok lho loh nah wah hah heh hmm hm oh eh ah ih uh duh
cie gue sm lg ak ama mie cs wa ig fb yt pc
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

ABBREVIATIONS = """HP TV PT CV SD SMP SMA SMK TK SIM KTP KK STNK BPKB NPWP BPJS UMR PHK RT RW HRD RI TNI DPR DPRD MPR DKI DIY KPK KPU PBB UU
UUD Rp WIB WITA WIT BBM BRI BCA BNI PLN ATM CEO AI UI UGM ITB IPB UIN UNJ UNPAD UNDIP UNAIR KRL MRT LRT TPS TKI UKM UMKM OSIS RSUD BUMN APBN
APBD MUI PSSI PNS ASN PPN PPh KUHP KBBI EYD NKRI SBY PAUD SPBU BPOM BMKG BNPB Polri""".split()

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
Sumedang Majalengka Indramayu Kuningan Pangandaran Cimahi Pandeglang Lebak Rangkasbitung Situbondo Bondowoso Lumajang
Nganjuk Magetan Ngawi Pacitan Trenggalek Pamekasan Sampang Sragen Karanganyar Sukoharjo Wonogiri Purworejo Purbalingga Banjarnegara
Rembang Pati Blora Grobogan Pemalang Batang Kendal Gunungkidul Sumbawa Bima Flores Ende Maumere Singaraja Ubud Kuta Gianyar Tabanan
Tanjungpinang Dumai Bukittinggi Payakumbuh Pematangsiantar Binjai Lhokseumawe Nias Toraja Parepare Palopo Bulukumba Minahasa Tomohon Bitung
Singkawang Kutai Nunukan Timika Nabire Wamena Manokwari Ciputat Pamulang Cibubur Cengkareng Grogol Kalideres Pancoran Jagakarsa Lebak
Skotlandia Kroasia Swiss Swedia Norwegia Denmark Finlandia Polandia Yunani Austria Belgia Irlandia Meksiko Brasil Argentina Pakistan
Islam Kristen Katolik Hindu Buddha Konghucu Allah Muhammadiyah Alquran Januari Februari Maret April Mei Juni Juli Agustus September
Oktober November Desember Sunda Betawi Minang Batak Bugis Melayu Dayak Tionghoa Portugis Monas Priok Majapahit Sriwijaya Diponegoro Kartini
Pertamina Indomaret Alfamart Transjakarta Pramuka Pancasila Garuda""".split()
# these are also normal words, so the lowercase word is kept
ALSO_LOWERCASE = set("pati rembang medan budi rahmat minggu rabu garut solo padang palu malang tuban kudus serang blok indah sari dewi lestari fajar cempaka kuningan natal wahyu garuda pramuka bangka tegal menteng kamis agus saputra grab ganjar gambir demak merapi batang melayu maret mei lebak kendal".split())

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
sundal bencong banci pepek titit itil jembut pukimak bangke budug sontoloyo ngewe ngocok toket pantek dancuk cukimai""".split()


def read(path):
    """returns {word: (frequency, offensive)}, {word: [(next word, 0..15)]} and {not a word: correct spelling} for a binary dictionary (format 2 or 202)"""
    data = open(path, "rb").read()
    words, by_position, links, corrections = {}, {}, [], {}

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
                size = int.from_bytes(data[p:p + 2], "big")
                if flags & 2:
                    corrections[word] = data[p + 3:p + size - 1].decode("latin-1")
                    del words[word]
                p += size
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
    return words, next_words, corrections


def write(words, bigrams, corrections, header, version=202):
    """words: {word: (frequency 0..255, offensive)}, corrections: {not a word: correct spelling}, bigrams: {word: [(next word, 0..15)]}, header: {key: value}"""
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
    words={**words,**{w:(0,False) for w in corrections}}
    sc={w:b'\x0f'+b''.join(c.encode('latin-1') for c in t)+b'\x1f' for w,t in corrections.items()} # 15 is the probability for "whitelist"
    sc={w:(len(b)+2).to_bytes(2,'big')+b for w,b in sc.items()}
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
                n.size=p; p+=n.csize+len(sc.get(n.word,b''))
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
                    p=n.size+n.csize+len(sc.get(n.word,b''))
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
            if n.word in sc: f|=8|2
            out.append(f); chars(n.chars)
            if len(n.chars)>1: out.append(0x1f)
            if n.word is not None: out.append(words[n.word][0])
            if n.kids: out.extend((arrpos[id(n.kids)]-n.size).to_bytes(n.csize,'big'))
            out.extend(sc.get(n.word,b''))
            for i,(t,q) in enumerate(l or ()):
                k=bsize[n.word][i]; o=node[t].addr-(len(out)+1)
                out.append((0x80 if i<len(l)-1 else 0)|(0x40 if o<0 else 0)|k<<4|q); out.extend(abs(o).to_bytes(k,'big'))
    assert len(out)==end
    return bytes(out)


def all_corrections():
    result = {}
    endings = ["", "nya", "ku", "mu", "lah", "kah", "pun"]
    for word, target in CORRECTIONS.items():
        for e in endings if not target.endswith(("pun", "nya")) and target[0].islower() else [""]: result[word + e] = target + e
    for prefix, places in (("di", PLACES_DI), ("ke", PLACES_KE)):
        for place in places:
            target = prefix + " " + (place.capitalize() if place == "indonesia" else place)
            for e in ("", "nya", "lah"): result.setdefault(prefix + place + e, target + e)
    return result


def edits(word):
    """words with one typing mistake"""
    letters = "abcdefghijklmnopqrstuvwxyz"
    for i in range(len(word) + 1):
        a, b = word[:i], word[i:]
        if b: yield a + b[1:]
        if len(b) > 1: yield a + b[1] + b[0] + b[2:]
        for c in letters:
            yield a + c + b
            if b: yield a + c + b[1:]


def related(word):
    """whether the parts of a word with hyphen have something in common, e.g. teman-temannya"""
    first, second = word.lower().split("-", 1)
    return any(first[i:i + 3] in second for i in range(max(1, len(first) - 2)))


def keep(word, frequency, zipf):
    if word in SKIP or re.search("[a-z](Nya|Mu|Ku)$", word):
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


def main(source, hunspell, target):
    words, next_words, _ = read(source)
    zipf = {w: math.log10(f * 1e9) for w, f in wordfreq.get_frequency_dict("id", "best").items()}
    english = wordfreq.get_frequency_dict("en", "small")
    reference = spylls.hunspell.Dictionary.from_files(hunspell)
    corrections = all_corrections()

    # the dictionary uses a different scale, get it from words in both sources
    bins = collections.defaultdict(list)
    for word, (frequency, _) in words.items():
        if frequency > 1 and word in zipf: bins[round(zipf[word] * 5)].append(frequency)
    scale = {b: statistics.median(l) for b, l in bins.items() if len(l) > 20}

    def frequency_for(word, default):
        if word not in zipf: return default
        b = min(max(round(zipf[word] * 5), min(scale)), max(scale))
        return int(scale[b])

    result = {w: f for w, (f, _) in words.items() if keep(w, f, zipf) and w not in corrections}
    print("kept", len(result), "of", len(words))
    known = {w.lower() for w in result}

    def add(word, frequency):
        result[word] = max(result.get(word, 0), frequency)
        known.add(word.lower())

    def standard(word):
        """whether the word is in the reference, or is a regular form of a known word"""
        if reference.lookup(word): return True
        for prefix in ("", "di", "ter", "ber", "se", "ke"):
            for ending in ("", "nya", "ku", "mu", "lah", "kah", "pun", "kan", "i", "an", "kannya"):
                base = word[len(prefix):len(word) - len(ending)]
                if (prefix or ending) and len(base) > 3 and word == prefix + base + ending and base in result and result[base] > 60: return True
        return False

    for word, z in zipf.items():
        if z >= 3.3 and word not in known and word not in english and word not in corrections and word not in SKIP \
                and re.fullmatch("[a-z]{4,}", word) and not re.search(r"(.)\1\1|(ha|he|wk){2}", word) and standard(word):
            add(word, frequency_for(word, 0))

    # plain words of the reference that are not in any text, if they are not similar to a common word (would hide typos)
    common = {w.lower() for w, f in result.items() if f >= 90}
    for entry in reference.dic.words:
        word = entry.stem
        if words.get(word, (0,))[0] == 1 and word not in known and word not in corrections and word not in SKIP \
                and re.fullmatch("[a-z]{4,}", word) and not any(e in common for e in edits(word)):
            add(word, 1)
    for word in SHORT + LOANWORDS:
        if word not in known: add(word, frequency_for(word, 70))
    for frequency, informal in INFORMAL.items():
        for word in informal.split(): add(word, max(frequency_for(word, 0), frequency))
    renamed = {}
    for word in CAPITALIZED + ABBREVIATIONS:
        lower = word.lower()
        add(word, max(result.get(lower, 0), frequency_for(lower, 70)))
        if lower not in ALSO_LOWERCASE and result.pop(lower, None): renamed[lower] = word
    # the standard spelling should be at least as frequent as the other ones
    for word in list(corrections):
        correct = corrections[word]
        if " " not in correct and correct not in result and correct.lower() not in known:
            if word in zipf or word in CORRECTIONS: print("standard spelling was missing:", word, correct)
            if word in CORRECTIONS: result[correct] = 70
            else: del corrections[word]; continue
        if correct in result: result[correct] = max(result[correct], frequency_for(word, 0), words.get(word, (0,))[0])
        for w in (word, word.capitalize()): result.pop(w, None)
    print("result", len(result), "corrections", len(corrections))

    links = {}
    for word, l in next_words.items():
        word = renamed.get(word, word)
        l = [(renamed.get(w, w), f) for w, f in l if w not in corrections]
        l = [(w, f) for w, f in l if w in result]
        if word in result and l and word not in links: links[word] = l
    print("next words", sum(map(len, links.values())))

    header = {"date": "1798761600", "dictionary": "main:id", "description": "Indonesian, cleaned for Xboard", "locale": "id", "version": OUT_VERSION}
    content = {w: (f, w.lower() in OFFENSIVE) for w, f in result.items()}
    data = write(content, links, corrections, header)
    open(target, "wb").write(data)
    assert read(target) == (content, links, corrections)
    print("bytes", len(data))


if __name__ == "__main__":
    main(*sys.argv[1:])
