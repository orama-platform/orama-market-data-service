-- EODHD provider markets to exchanges
insert into provider_market_exchange (provider_market_id, exchange_id)
select pm.id, e.id
from (values ('EODHD', 'US', 'XNAS'),
             ('EODHD', 'US', 'XNYS'),

             ('EODHD', 'LSE', 'XLON'),

             ('EODHD', 'TO', 'XTSE'),

             ('EODHD', 'PA', 'XPAR'),

             ('EODHD', 'AS', 'XAMS'),

             ('EODHD', 'BR', 'XBRU'),

             ('EODHD', 'LS', 'XLIS'),

             ('EODHD', 'MC', 'BMEX'),

             ('EODHD', 'IR', 'XDUB'),

             ('EODHD', 'CO', 'XCSE'),

             ('EODHD', 'ST', 'XSTO'),

             ('EODHD', 'HE', 'XHEL'),

             ('EODHD', 'OL', 'XOSL'),

             ('EODHD', 'VI', 'XWBO'),

             ('EODHD', 'XETRA', 'XETR'),
             ('EODHD', 'F', 'XFRA'),

             ('EODHD', 'SW', 'XSWX')) as mapping(provider_code, market_code, exchange_mic)
         join provider p
              on p.code = mapping.provider_code
         join provider_market pm
              on pm.provider_id = p.id
              and pm.code = mapping.market_code
         join exchange e
              on e.mic = mapping.exchange_mic
on conflict do nothing;