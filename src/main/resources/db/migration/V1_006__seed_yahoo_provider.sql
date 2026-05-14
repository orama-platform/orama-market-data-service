
-- Yahoo Provider
insert into provider (name, code)
values ('Yahoo Finance', 'YAHOO')
on conflict (code) do update
    set name = excluded.name
    where provider.name is distinct from excluded.name;

insert into exchange_identifier (exchange_id, provider_id, provider_code, suffix)
select e.id, p.id, v.provider_code, v.suffix
from (
    values
        ('XNAS', 'NMS', null), -- Nasdaq Global Select; sample: AAPL
        ('XNAS', 'NGM', null), -- Nasdaq Global Market; sample: SOUN
        ('XNAS', 'NCM', null), -- Nasdaq Capital Market; sample: RGTI
        ('XNYS', 'NYQ', null), -- New York Stock Exchange; sample: IBM
        ('XLON', 'LSE', '.L'), -- London Stock Exchange; sample: VOD.L
        ('XTSE', 'TOR', '.TO'), -- Toronto Stock Exchange; sample: RY.TO
        ('XPAR', 'PAR', '.PA'), -- Euronext Paris; sample: AIR.PA
        ('XAMS', 'AMS', '.AS'), -- Euronext Amsterdam; sample: ASML.AS
        ('XBRU', 'BRU', '.BR'), -- Euronext Brussels; sample: ABI.BR
        ('XLIS', 'LIS', '.LS'), -- Euronext Lisbon; sample: EDP.LS
        ('BMEX', 'MCE', '.MC'), -- BME / Madrid; sample: SAN.MC
        ('XDUB', 'ISE', '.IR'), -- Euronext Dublin; sample: BIRG.IR
        ('XCSE', 'CPH', '.CO'), -- Nasdaq Copenhagen; sample: NOVO-B.CO
        ('XSTO', 'STO', '.ST'), -- Nasdaq Stockholm; sample: VOLV-B.ST
        ('XOSL', 'OSL', '.OL'), -- Oslo Stock Exchange; sample: EQNR.OL
        ('XHEL', 'HEL', '.HE'), -- Nasdaq Helsinki; sample: NOKIA.HE
        ('XPRA', 'PRA', '.PR'), -- Prague Stock Exchange; sample: CEZ.PR
        ('XFRA', 'FRA', '.F'), -- Frankfurt; sample: SAP.F
        ('XETR', 'GER', '.DE'), -- Xetra; sample: SAP.DE
        ('XWBO', 'VIE', '.VI'), -- Vienna; sample: EBS.VI
        ('XSWX', 'EBS', '.SW'), -- SIX Swiss Exchange; sample: NESN.SW
        ('XBUD', 'BUD', '.BD'), -- Budapest; sample: OPT.BD
        ('XWAR', 'WSE', '.WA'), -- Warsaw; sample: PKN.WA
        ('XMIL', 'MIL', '.MI'), -- Borsa Italiana; sample: ENI.MI
        ('XASX', 'ASX', '.AX'), -- Australian Securities Exchange; sample: BHP.AX
        ('XTKS', 'JPX', '.T'), -- Tokyo Stock Exchange; sample: 7203.T
        ('XKRX', 'KSC', '.KS'), -- Korea Stock Market; sample: 005930.KS
        ('XSHE', 'SHZ', '.SZ'), -- Shenzhen; sample: 000001.SZ
        ('XSHG', 'SHH', '.SS'), -- Shanghai; sample: 600519.SS
        ('XTAI', 'TAI', '.TW'), -- Taiwan Stock Exchange; sample: 2330.TW
        ('XHKG', 'HKG', '.HK'), -- Hong Kong; sample: 0700.HK
        ('XNSE', 'NSI', '.NS'), -- National Stock Exchange of India; sample: RELIANCE.NS
        ('XBOM', 'BSE', '.BO'), -- BSE; sample: RELIANCE.NS
        ('XSES', 'SES', '.SI'), -- Singapore; sample: D05.SI
        ('XBUE', 'BUE', '.BA'), -- Buenos Aires; sample: GGAL.BA
        ('BVMF', 'SAO', '.SA'), -- B3; sample: PETR4.SA
        ('XMEX', 'MEX', '.MX') -- Mexican Stock Exchange; sample: WALMEX.MX
) as v(mic, provider_code, suffix)
left join exchange e on e.mic = v.mic
left join provider p on p.code = 'YAHOO'
on conflict (provider_id, provider_code) do update
    set exchange_id = excluded.exchange_id,
        suffix = excluded.suffix
    where (exchange_identifier.exchange_id, exchange_identifier.suffix)
        is distinct from (excluded.exchange_id, excluded.suffix);
