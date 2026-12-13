
-- EODHD Provider
insert into provider (name, code)
values ('EODHD', 'EODHD')
on conflict (code) do update
    set name = excluded.name
    where provider.name is distinct from excluded.name;

insert into exchange_identifier (exchange_id, provider_id, provider_code, suffix)
select e.id, p.id, v.provider_code, v.suffix
from (
    values
        ('XNAS', 'NASDAQ', '.US'), -- NASDAQ
        ('XNYS', 'NYSE', '.US'), -- New York Stock Exchange
        ('XLON', 'LSE', '.LSE'), -- London Stock Exchange
        ('XTSE', 'TO', '.TO'), -- Toronto Stock Exchange
        ('XPAR', 'PA', '.PA'), -- Euronext Paris
        ('XAMS', 'AS', '.AS'), -- Euronext Amsterdam
        ('XBRU', 'BR', '.BR'), -- Euronext Brussels
        ('XLIS', 'LS', '.LS'), -- Euronext Lisbon
        ('BMEX', 'MC', '.MC'), -- BME / Madrid
        ('XDUB', 'IR', '.IR'), -- Euronext Dublin
        ('XCSE', 'CO', '.CO'), -- Nasdaq Copenhagen
        ('XSTO', 'ST', '.ST'), -- Stockholm
        ('XOSL', 'OL', '.OL'), -- Oslo Stock Exchange
        ('XHEL', 'HE', '.HE'), -- Nasdaq Helsinki
        ('XPRA', 'PR', '.PR'), -- Prague Stock Exchange
        ('XFRA', 'F', '.F'), -- Frankfurt
        ('XETR', 'XETRA', '.XETRA'), -- Xetra
        ('XWBO',  'VI', '.VI'), -- Vienna
        ('XSWX', 'SW', '.SW'), -- SIX Swiss Exchange
        ('XBUD', 'BUD', '.BUD'), -- Budapest
        ('XWAR', 'WAR', '.WAR'), -- Warsaw
        ('XASX', 'AU', '.AU'), -- Australian Securities Exchange
        ('XKRX', 'KO', '.KO'), -- Korea Stock Market)
        ('XSHE', 'SHE', '.SHE'), -- Shenzhen
        ('XSHG', 'SHG', '.SHG'), -- Shanghai
        ('XTAI', 'TW', '.TW'), -- Taiwan Stock Exchange
        ('XBUE', 'BA', '.BA'), -- Buenos Aires
        ('BVMF', 'SA', '.SA'), -- B3
        ('XMEX', 'MX', '.MX') -- Mexican Stock Exchange
) as v(mic, provider_code, suffix)
left join exchange e on e.mic = v.mic
left join provider p on p.code = 'EODHD'
on conflict (provider_id, provider_code) do update
    set exchange_id = excluded.exchange_id,
        suffix = excluded.suffix
    where (exchange_identifier.exchange_id, exchange_identifier.suffix)
        is distinct from (excluded.exchange_id, excluded.suffix);

-- EODHD provider markets
insert into provider_market (provider_id, code)
select
    ( select id from provider where code = 'EODHD'),
    market.code
from (
    values
        -- United States
        ('US'),

        -- United Kingdom
        ('LSE'),

        -- Canada
        ('TO'),

        -- France
        ('PA'),

        -- Netherlands
        ('AS'),

        -- Belgium
        ('BR'),

        -- Portugal
        ('LS'),

        -- Spain
        ('MC'),

        -- Denmark
        ('CO'),

        -- Sweden
        ('ST'),

        -- Finland
        ('HE'),

        -- Norway
        ('OL'),

        -- Switzerland
        ('SW'),

        -- Germany
        ('F'),
        ('XETRA'),

        -- Austria
        ('VI'),

        -- Ireland
        ('IR')

) as market(code)
on conflict (provider_id, code) do nothing;

-- EODHD universe discovery task
insert into universe_discovery_task (provider_market_id)
select pm.id
from provider_market pm
join provider p on p.id = pm.provider_id
where p.code = 'EODHD'
order by pm.id
on conflict (provider_market_id) do nothing;
