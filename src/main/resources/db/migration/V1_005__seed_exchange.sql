-- exchange reference data
-- based on ISO 10383 MIC codes (major venues)

insert into exchange (name, mic, country_code)
values
    -- United States
    ('NASDAQ', 'XNAS', 'US'),
    ('New York Stock Exchange', 'XNYS', 'US'),

    -- United Kingdom
    ('London Stock Exchange', 'XLON', 'GB'),

    -- Canada
    ('Toronto Stock Exchange', 'XTSE', 'CA'),

    -- France
    ('Euronext Paris', 'XPAR', 'FR'),

    -- Netherlands
    ('Euronext Amsterdam', 'XAMS', 'NL'),

    -- Belgium
    ('Euronext Brussels', 'XBRU', 'BE'),

    -- Portugal
    ('Euronext Lisbon', 'XLIS', 'PT'),

    -- Spain
    ('Madrid Exchange', 'BMEX', 'ES'),

    -- Ireland
    ('Euronext Dublin', 'XDUB', 'IE'),

    -- Denmark
    ('Nasdaq Copenhagen', 'XCSE', 'DK'),

    -- Sweden
    ('Nasdaq Stockholm', 'XSTO', 'SE'),

    -- Norway
    ('Oslo Stock Exchange', 'XOSL', 'NO'),

    -- Finland
    ('Helsenki Exchange', 'XHEL', 'FI'),

    -- Czech Republic
    ('Prague Stock Exchange', 'XPRA', 'CZ'),

    -- Germany
    ('Frankfurt Exchange', 'XFRA', 'DE'),
    ('Xetra', 'XETR', 'DE'),

    -- Austria
    ('Vienna Exchange', 'XWBO', 'AT'),

    -- Switzerland
    ('SIX Swiss Exchange', 'XSWX', 'CH'),

    -- Hungary
    ('Budapest Stock Exchange', 'XBUD', 'HU'),

    -- Poland
    ('Warsaw Stock Exchange', 'XWAR',  'PL'),

    -- Italy
    ('Borsa Italiana', 'XMIL', 'IT'),

    -- Australia
    ('Australian Securities Exchange', 'XASX', 'AU'),

    -- Japan
    ('Tokyo Stock Exchange', 'XTKS', 'JP'),

    -- South Korea
    ('Korean Exchange', 'XKRX', 'KR'),

    -- China
    ('Shenzhen Stock Exchange', 'XSHE', 'CN'),
    ('Shanghai Stock Exchange', 'XSHG', 'CN'),

    -- Taiwan Stock Exchange
    ('Taiwan Stock Exchange', 'XTAI', 'TW'),

    -- Hong Kong
    ('Hong Kong Stock Exchange', 'XHKG', 'HK'),

    -- India
    ('National Stock Exchange of India', 'XNSE', 'IN'),
    ('BSE', 'XBOM', 'IN'),

    -- Singapore
    ('Singapore Exchange', 'XSES', 'SG'),

    -- Argentina
    ('Buenos Aires Exchange', 'XBUE', 'AR'),

    -- Brazil
    ('B3 - Brasil Bolsa Balcão', 'BVMF', 'BR'),

    -- Mexico
    ('Mexican Stock Exchange', 'XMEX', 'MX')

on conflict (mic) do update
    set
        name = excluded.name,
        country_code = excluded.country_code;
