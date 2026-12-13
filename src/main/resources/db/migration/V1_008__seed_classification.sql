
-- sector reference data
insert into sector (name)
values
    ('Industrials'),
    ('Basic Materials'),
    ('Consumer Cyclical'),
    ('Financial Services'),
    ('Real Estate'),
    ('Consumer Defensive'),
    ('Healthcare'),
    ('Utilities'),
    ('Communication Services'),
    ('Energy'),
    ('Technology')
on conflict (name) do nothing;

-- industry reference data
with industry_seed(sector_name, industry_name) as (
    values
        -- Industrials
        ('Industrials', 'Aerospace & Defense'),
        ('Industrials', 'Specialty Business Services'),
        ('Industrials', 'Consulting Services'),
        ('Industrials', 'Rental & Leasing Services'),
        ('Industrials', 'Security & Protection Services'),
        ('Industrials', 'Staffing & Employment Services'),
        ('Industrials', 'Conglomerates'),
        ('Industrials', 'Engineering & Construction'),
        ('Industrials', 'Infrastructure Operations'),
        ('Industrials', 'Building Products & Equipment'),
        ('Industrials', 'Farm & Heavy Construction Machinery'),
        ('Industrials', 'Industrial Distribution'),
        ('Industrials', 'Business Equipment & Supplies'),
        ('Industrials', 'Specialty Industrial Machinery'),
        ('Industrials', 'Metal Fabrication'),
        ('Industrials', 'Pollution & Treatment Controls'),
        ('Industrials', 'Tools & Accessories'),
        ('Industrials', 'Electrical Equipment & Parts'),
        ('Industrials', 'Airports & Air Services'),
        ('Industrials', 'Airlines'),
        ('Industrials', 'Railroads'),
        ('Industrials', 'Marine Shipping'),
        ('Industrials', 'Trucking'),
        ('Industrials', 'Integrated Freight & Logistics'),
        ('Industrials', 'Waste Management'),

        -- Basic Materials
        ('Basic Materials', 'Agricultural Inputs'),
        ('Basic Materials', 'Building Materials'),
        ('Basic Materials', 'Chemicals'),
        ('Basic Materials', 'Specialty Chemicals'),
        ('Basic Materials', 'Lumber & Wood Production'),
        ('Basic Materials', 'Paper & Paper Products'),
        ('Basic Materials', 'Aluminum'),
        ('Basic Materials', 'Copper'),
        ('Basic Materials', 'Other Industrial Metals & Mining'),
        ('Basic Materials', 'Gold'),
        ('Basic Materials', 'Silver'),
        ('Basic Materials', 'Other Precious Metals & Mining'),
        ('Basic Materials', 'Coking Coal'),
        ('Basic Materials', 'Steel'),

        -- Consumer Cyclical
        ('Consumer Cyclical', 'Auto & Truck Dealerships'),
        ('Consumer Cyclical', 'Auto Manufacturers'),
        ('Consumer Cyclical', 'Auto Parts'),
        ('Consumer Cyclical', 'Recreational Vehicles'),
        ('Consumer Cyclical', 'Furnishings, Fixtures & Appliances'),
        ('Consumer Cyclical', 'Residential Construction'),
        ('Consumer Cyclical', 'Textile Manufacturing'),
        ('Consumer Cyclical', 'Apparel Manufacturing'),
        ('Consumer Cyclical', 'Footwear & Accessories'),
        ('Consumer Cyclical', 'Packaging & Containers'),
        ('Consumer Cyclical', 'Personal Services'),
        ('Consumer Cyclical', 'Restaurants'),
        ('Consumer Cyclical', 'Apparel Retail'),
        ('Consumer Cyclical', 'Department Stores'),
        ('Consumer Cyclical', 'Home Improvement Retail'),
        ('Consumer Cyclical', 'Luxury Goods'),
        ('Consumer Cyclical', 'Internet Retail'),
        ('Consumer Cyclical', 'Specialty Retail'),
        ('Consumer Cyclical', 'Gambling'),
        ('Consumer Cyclical', 'Leisure'),
        ('Consumer Cyclical', 'Lodging'),
        ('Consumer Cyclical', 'Resorts & Casinos'),
        ('Consumer Cyclical', 'Travel Services'),

        -- Financial Services
        ('Financial Services', 'Asset Management'),
        ('Financial Services', 'Banks - Diversified'),
        ('Financial Services', 'Banks - Regional'),
        ('Financial Services', 'Mortgage Finance'),
        ('Financial Services', 'Capital Markets'),
        ('Financial Services', 'Financial Data & Stock Exchanges'),
        ('Financial Services', 'Insurance - Life'),
        ('Financial Services', 'Insurance - Property & Casualty'),
        ('Financial Services', 'Insurance - Reinsurance'),
        ('Financial Services', 'Insurance - Specialty'),
        ('Financial Services', 'Insurance Brokers'),
        ('Financial Services', 'Insurance - Diversified'),
        ('Financial Services', 'Shell Companies'),
        ('Financial Services', 'Financial Conglomerates'),
        ('Financial Services', 'Credit Services'),

        -- Real Estate
        ('Real Estate', 'Real Estate - Development'),
        ('Real Estate', 'Real Estate Services'),
        ('Real Estate', 'Real Estate - Diversified'),
        ('Real Estate', 'REIT - Healthcare Facilities'),
        ('Real Estate', 'REIT - Hotel & Motel'),
        ('Real Estate', 'REIT - Industrial'),
        ('Real Estate', 'REIT - Office'),
        ('Real Estate', 'REIT - Residential'),
        ('Real Estate', 'REIT - Retail'),
        ('Real Estate', 'REIT - Mortgage'),
        ('Real Estate', 'REIT - Specialty'),
        ('Real Estate', 'REIT - Diversified'),

        -- Consumer Defensive
        ('Consumer Defensive', 'Beverages - Brewers'),
        ('Consumer Defensive', 'Beverages - Wineries & Distilleries'),
        ('Consumer Defensive', 'Beverages - Non-Alcoholic'),
        ('Consumer Defensive', 'Confectioners'),
        ('Consumer Defensive', 'Farm Products'),
        ('Consumer Defensive', 'Household & Personal Products'),
        ('Consumer Defensive', 'Packaged Foods'),
        ('Consumer Defensive', 'Education & Training Services'),
        ('Consumer Defensive', 'Discount Stores'),
        ('Consumer Defensive', 'Food Distribution'),
        ('Consumer Defensive', 'Grocery Stores'),
        ('Consumer Defensive', 'Tobacco'),

        -- Healthcare
        ('Healthcare', 'Biotechnology'),
        ('Healthcare', 'Drug Manufacturers - General'),
        ('Healthcare', 'Drug Manufacturers - Specialty & Generic'),
        ('Healthcare', 'Healthcare Plans'),
        ('Healthcare', 'Medical Care Facilities'),
        ('Healthcare', 'Pharmaceutical Retailers'),
        ('Healthcare', 'Health Information Services'),
        ('Healthcare', 'Medical Devices'),
        ('Healthcare', 'Medical Instruments & Supplies'),
        ('Healthcare', 'Diagnostics & Research'),
        ('Healthcare', 'Medical Distribution'),

        -- Utilities
        ('Utilities', 'Utilities - Independent Power Producers'),
        ('Utilities', 'Utilities - Renewable'),
        ('Utilities', 'Utilities - Regulated Water'),
        ('Utilities', 'Utilities - Regulated Electric'),
        ('Utilities', 'Utilities - Regulated Gas'),
        ('Utilities', 'Utilities - Diversified'),

        -- Communication Services
        ('Communication Services', 'Telecom Services'),
        ('Communication Services', 'Advertising Agencies'),
        ('Communication Services', 'Publishing'),
        ('Communication Services', 'Broadcasting'),
        ('Communication Services', 'Entertainment'),
        ('Communication Services', 'Internet Content & Information'),
        ('Communication Services', 'Electronic Gaming & Multimedia'),

        -- Energy
        ('Energy', 'Oil & Gas Drilling'),
        ('Energy', 'Oil & Gas E&P'),
        ('Energy', 'Oil & Gas Integrated'),
        ('Energy', 'Oil & Gas Midstream'),
        ('Energy', 'Oil & Gas Refining & Marketing'),
        ('Energy', 'Oil & Gas Equipment & Services'),
        ('Energy', 'Thermal Coal'),
        ('Energy', 'Uranium'),

        -- Technology
        ('Technology', 'Information Technology Services'),
        ('Technology', 'Software - Application'),
        ('Technology', 'Software - Infrastructure'),
        ('Technology', 'Communication Equipment'),
        ('Technology', 'Computer Hardware'),
        ('Technology', 'Consumer Electronics'),
        ('Technology', 'Electronic Components'),
        ('Technology', 'Electronics & Computer Distribution'),
        ('Technology', 'Scientific & Technical Instruments'),
        ('Technology', 'Semiconductor Equipment & Materials'),
        ('Technology', 'Semiconductors'),
        ('Technology', 'Solar')
)
insert into industry (sector_id, name)
select s.id, i.industry_name
from industry_seed i
join sector s on s.name = i.sector_name
on conflict (sector_id, name) do nothing;

-- sector aliases
with sector_alias_seed(sector_name, alias) as (
    values
        ('Basic Materials', 'Materials'),
        ('Consumer Cyclical', 'Consumer Cyclicals'),
        ('Consumer Cyclical', 'Consumer Discretionary'),
        ('Consumer Defensive', 'Consumer Staples'),
        ('Consumer Defensive', 'Consumer Non-Cyclical'),
        ('Financial Services', 'Financials'),
        ('Healthcare', 'Health Care'),
        ('Technology', 'Tech'),
        ('Technology', 'Information Technology')
)
insert into sector_alias (sector_id, alias)
select (select s.id from sector s where s.name = a.sector_name), a.alias
from sector_alias_seed a
on conflict (lower(alias)) do nothing;

-- industry aliases
with industry_alias_seed(sector_name, industry_name, alias) as (
    values
        ('Industrials', 'Aerospace & Defense', 'Aerospace & Defence'),
        ('Industrials', 'Aerospace & Defense', 'Aerospace and Defense'),
        ('Basic Materials', 'Aluminum', 'Aluminium'),
        ('Consumer Cyclical', 'Auto Manufacturers', 'Automobile Manufacturers'),
        ('Consumer Cyclical', 'Auto Parts', 'Automotive Parts'),
        ('Consumer Cyclical', 'Internet Retail', 'Online Retail'),
        ('Consumer Cyclical', 'Internet Retail', 'E-Commerce Retail'),
        ('Financial Services', 'Banks - Diversified', 'Diversified Banks'),
        ('Financial Services', 'Banks - Regional', 'Regional Banks'),
        ('Financial Services', 'Insurance - Life', 'Life Insurance'),
        ('Financial Services', 'Insurance - Property & Casualty', 'Property & Casualty Insurance'),
        ('Financial Services', 'Insurance - Property & Casualty', 'Property and Casualty Insurance'),
        ('Financial Services', 'Insurance - Reinsurance', 'Reinsurance'),
        ('Financial Services', 'Insurance - Specialty', 'Specialty Insurance'),
        ('Financial Services', 'Insurance - Diversified', 'Diversified Insurance'),
        ('Real Estate', 'Real Estate - Development', 'Real Estate Development'),
        ('Real Estate', 'REIT - Healthcare Facilities', 'Healthcare REITs'),
        ('Real Estate', 'REIT - Hotel & Motel', 'Hotel & Motel REITs'),
        ('Real Estate', 'REIT - Industrial', 'Industrial REITs'),
        ('Real Estate', 'REIT - Office', 'Office REITs'),
        ('Real Estate', 'REIT - Residential', 'Residential REITs'),
        ('Real Estate', 'REIT - Retail', 'Retail REITs'),
        ('Real Estate', 'REIT - Mortgage', 'Mortgage REITs'),
        ('Real Estate', 'REIT - Specialty', 'Specialty REITs'),
        ('Real Estate', 'REIT - Diversified', 'Diversified REITs'),
        ('Healthcare', 'Biotechnology', 'Biotech'),
        ('Communication Services', 'Telecom Services', 'Telecommunications Services'),
        ('Energy', 'Oil & Gas E&P', 'Oil & Gas Exploration & Production'),
        ('Energy', 'Oil & Gas E&P', 'Oil and Gas Exploration and Production'),
        ('Energy', 'Oil & Gas Integrated', 'Integrated Oil & Gas'),
        ('Technology', 'Information Technology Services', 'IT Services'),
        ('Technology', 'Software - Application', 'Application Software'),
        ('Technology', 'Software - Infrastructure', 'Infrastructure Software'),
        ('Industrials', 'Railroads', 'Railways')
)
insert into industry_alias(industry_id, alias)
select (
    select i.id
    from industry i
    join sector s on s.id = i.sector_id
    where s.name = a.sector_name
      and i.name = a.industry_name
), a.alias
from industry_alias_seed a
on conflict (lower(alias)) do nothing;