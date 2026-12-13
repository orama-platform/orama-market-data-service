-- Audit Helper (updated_at)
create
or replace function set_updated_at()
returns trigger as $$
begin
    new.updated_at := statement_timestamp();
return new;
end;
$$
language plpgsql;

-- Country
create table country
(
    iso_code_2 varchar(2)   not null,
    iso_code_3 varchar(3)   not null,
    name       varchar(128) not null,

    constraint pk_country
        primary key (iso_code_2),

    constraint uk_country_iso_code_3
        unique (iso_code_3),

    constraint ck_country_iso2_format
        check (iso_code_2 ~ '^[A-Z]{2}$') ,

    constraint ck_country_iso3_format
        check (iso_code_3 ~ '^[A-Z]{3}$'),

    constraint ck_country_name_not_blank
        check (btrim(name) <> ''),

    constraint ck_country_name_trimmed
        check (btrim(name) = name)
);

-- supports lookup ignoring case
create index idx_country_name_normalized
    on country (lower(name));

create table country_alias
(
    iso_code_2 varchar(2)   not null,
    alias      varchar(128) not null,

    constraint fk_country_alias_country
        foreign key (iso_code_2)
            references country (iso_code_2),

    constraint ck_country_alias_alias_not_blank
        check (btrim(alias) <> ''),

    constraint ck_country_alias_alias_trimmed
        check (btrim(alias) = alias)
);

create unique index idx_country_alias_alias_normalized
    on country_alias (lower(alias));

create index idx_country_alias_iso2
    on country_alias (iso_code_2);

-- Currency
create table currency
(
    code   varchar(3)  not null,
    name   varchar(64) not null,
    symbol varchar(8),
    parent_code varchar(3),
    factor numeric(19, 8) default 1,

    constraint pk_currency
        primary key (code),

    constraint fk_currency_parent_currency
        foreign key (parent_code)
        references currency (code)
        on update restrict
        on delete restrict,

    constraint ck_currency_code_format
        check (code ~ '^[A-Z]{3}$'),

    constraint ck_currency_name_not_blank
        check (btrim(name) <> ''),

    constraint ck_currency_name_trimmed
        check (btrim(name) = name),

    constraint ck_currency_symbol_not_blank
        check (btrim(symbol) <> ''),

    constraint ck_currency_symbol_trimmed
        check (btrim(symbol) = symbol),

    constraint fk_currency_factor
        check (factor > 0 and factor <> 'NaN'::numeric),

    constraint fk_currency_root_factor
        check (parent_code is not null or factor = 1),

    constraint ck_currency_not_own_parent
        check (parent_code is null or parent_code <> code)
);

-- Exchange
create table exchange
(
    id           bigint generated always as identity,

    name         varchar(256) not null,
    mic          varchar(4)   not null,
    country_code varchar(2)   not null,

    constraint pk_exchange
        primary key (id),

    constraint fk_exchange_country
        foreign key (country_code)
            references country (iso_code_2)
            on update restrict
            on delete restrict,

    constraint uk_exchange_mic
        unique (mic),

    constraint ck_exchange_name_not_blank
        check (btrim(name) <> ''),

    constraint ck_exchange_name_trimmed
        check (btrim(name) = name),

    constraint ck_exchange_mic_format
        check (mic ~ '^[A-Z0-9]{4}$'
)
    );

create index idx_exchange_country
    on exchange (country_code);

-- Provider
create table provider
(
    id   bigint generated always as identity,

    name varchar(128) not null,
    code varchar(32)  not null,
    cooldown_until timestamptz,

    constraint pk_provider
        primary key (id),

    constraint uk_provider_code
        unique (code),

    constraint ck_provider_code_format
        check (code ~ '^[A-Z0-9]{1,32}$'),

    constraint ck_provider_name_trimmed
        check (btrim(name) = name),

    constraint ck_provider_name_not_blank
        check (btrim(name) <> '')
);

-- Exchange Provider (mapping)
create table exchange_identifier
(
    id  bigint generated always as identity,

    exchange_id     bigint      not null,
    provider_id     bigint      not null,
    provider_code   varchar(32) not null,
    suffix          varchar(16),

    constraint pk_xid
        primary key (id),

    constraint fk_xid_exchange
        foreign key (exchange_id)
            references exchange (id)
            on update restrict
            on delete cascade,

    constraint fk_xid_provider
        foreign key (provider_id)
            references provider (id)
            on update restrict
            on delete restrict,

    constraint uk_xid_provider_code
        unique (provider_id, provider_code),

    constraint ck_xid_provider_code_trimmed
        check (btrim(provider_code) = provider_code),

    constraint ck_xid_provider_code_not_blank
        check (btrim(provider_code) <> ''),

    constraint ck_xid_provider_code_upper
        check (upper(provider_code) = provider_code),

    constraint ck_xid_suffix_upper
        check (suffix is null or upper(suffix) = suffix),

    constraint ck_xid_suffix_trimmed
        check (suffix is null or btrim(suffix) = suffix),

    constraint ck_xid_suffix_not_blank
        check (suffix is null or btrim(suffix) <> '')
);

create index idx_exchange_provider
    on exchange_identifier(provider_id, exchange_id);

-- Sector
create table sector
(
    id bigint generated always as identity,

    name varchar(128)   not null,

    constraint pk_sector
        primary key (id),

    constraint uk_sector_name
        unique (name),

    constraint ck_sector_name_trimmed
        check (btrim(name) = name),

    constraint ck_sector_name_not_blank
        check (btrim(name) <> '')
);

-- Sector alias
create table sector_alias
(
    sector_id   bigint  not null,
    alias varchar(128)   not null,

    constraint fk_sector_alias_sector
        foreign key (sector_id)
            references sector (id),

    constraint ck_sector_alias_alias_not_blank
        check (btrim(alias) <> ''),

    constraint ck_sector_alias_alias_trimmed
        check (btrim(alias) = alias)

);

create unique index idx_sector_alias_alias_normalized
    on sector_alias (lower(alias));

create index idx_sector_alias_sector_id
    on sector_alias (sector_id);

-- Industry
create table industry
(
    id bigint generated always as identity,

    name varchar(128)   not null,
    sector_id bigint    not null,

    constraint pk_industry
        primary key (id),

    constraint fk_industry_sector
        foreign key (sector_id)
        references sector (id)
        on update restrict
        on delete restrict,

    constraint uk_industry_sector_name
        unique (sector_id, name),

    constraint ck_industry_name_trimmed
        check (btrim(name) = name),

    constraint ck_industry_name_not_blank
        check (btrim(name) <> '')
);

-- Industry alias
create table industry_alias
(
    industry_id   bigint  not null,
    alias varchar(128)   not null,

    constraint fk_industry_alias_industry
        foreign key (industry_id)
            references industry (id),

    constraint ck_industry_alias_alias_not_blank
        check (btrim(alias) <> ''),

    constraint ck_industry_alias_alias_trimmed
        check (btrim(alias) = alias)

);

create unique index idx_industry_alias_alias_normalized
    on industry_alias (lower(alias));

create index idx_industry_alias_industry_id
    on industry_alias (industry_id);

-- Corporate
create table corporate
(
    id bigint generated always as identity,
    name            varchar(256) not null,
    lei             varchar(20),
    cik             varchar(10),
    country_code    varchar(2),
    industry_id     bigint,

    created_at  timestamptz not null default statement_timestamp(),
    updated_at  timestamptz not null default statement_timestamp(),

    constraint pk_corporate
        primary key (id),
    constraint uk_corporate_lei
        unique (lei),
    constraint uk_corporate_cik
        unique (cik),

    constraint fk_corporate_country
        foreign key (country_code)
        references country (iso_code_2)
        on delete restrict,
    constraint fk_corporate_industry
        foreign key (industry_id)
        references industry (id)
        on delete restrict,

    constraint ck_corporate_name_not_blank
        check (btrim(name) <> ''),
    constraint ck_corporate_name_trimmed
        check (btrim(name) = name),
    constraint ck_corporate_issuer_identifier
        check (lei is not null or cik is not null),
    constraint ck_corporate_lei_format
        check (lei ~ '^[A-Z0-9]{18}[0-9]{2}$'),
    constraint ck_corporate_cik_format
        check (cik ~ '^[0-9]{10}$')
);

create index idx_corporate_country
    on corporate (country_code);
create index idx_corporate_industry
    on corporate (industry_id);
create trigger trigger_corporate_set_updated_at
    before update on corporate
    for each row execute function set_updated_at();

-- Instrument
create table instrument
(
    id bigint generated always as identity,
    corporate_id bigint not null,
    isin varchar(12) not null,

    created_at  timestamptz not null default statement_timestamp(),
    updated_at  timestamptz not null default statement_timestamp(),

    constraint pk_instrument
        primary key (id),
    constraint uk_instrument_isin
        unique (isin),

    constraint fk_instrument_corporate
        foreign key (corporate_id)
        references corporate (id)
        on delete restrict,

    constraint ck_instrument_isin_format
        check (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$')
);

create index idx_instrument_corporate
    on instrument(corporate_id);

create trigger trigger_instrument_set_updated_at
    before update on instrument
    for each row execute function set_updated_at();

-- Instrument Snapshot
create table instrument_snapshot
(
    id bigint generated always as identity,

    instrument_id bigint not null,
    as_of_date date not null,

    shares_outstanding bigint not null,

    created_at timestamptz not null default statement_timestamp(),

    constraint pk_instrument_snapshot
        primary key (id),

    constraint fk_instrument_snapshot_instrument
        foreign key (instrument_id)
        references instrument (id)
        on delete restrict,

    constraint uk_instrument_snapshot_instrument_date
        unique (instrument_id, as_of_date),

    constraint ck_instrument_snapshot_shares_outstanding_positive
        check (shares_outstanding > 0)
);

-- Listing
create table listing
(
    id bigint generated always as identity ,
    instrument_id bigint not null,
    exchange_id bigint not null,
    ticker varchar(32) not null,
    trading_currency varchar(3) not null,

    created_at  timestamptz not null default statement_timestamp(),
    updated_at  timestamptz not null default statement_timestamp(),

    constraint pk_listing
        primary key (id),
    constraint uk_listing_exchange_ticker_instrument
        unique (exchange_id, ticker, instrument_id),

    constraint fk_listing_instrument
        foreign key (instrument_id)
        references instrument (id)
        on delete restrict,
    constraint fk_listing_exchange
        foreign key (exchange_id)
        references exchange (id)
        on delete restrict,
    constraint fk_listing_currency
        foreign key (trading_currency)
        references currency (code)
        on delete restrict,

    constraint ck_listing_ticker_not_blank
        check (btrim(ticker) <> ''),
    constraint ck_listing_ticker_trimmed
        check (btrim(ticker) = ticker),
    constraint ck_listing_ticker_upper
        check (ticker = upper(ticker))
);

create index idx_listing_instrument
    on listing (instrument_id);
create index idx_listing_ticker
    on listing (ticker);
create trigger trigger_listing_set_updated_at
    before update on listing
    for each row execute function set_updated_at();

-- Quote
create table quote
(
    id bigint generated always as identity,

    listing_id bigint not null,

    as_of_ts timestamptz not null,

    price     numeric(19, 4) not null,

    day_high  numeric(19, 4),
    day_low   numeric(19, 4),

    fifty_two_week_high numeric(19, 4),
    fifty_two_week_low numeric(19, 4),

    change_percent numeric(19, 4),

    created_at  timestamptz not null default statement_timestamp(),

    constraint pk_quote
        primary key (id),

    constraint fk_quote_listing
        foreign key (listing_id)
        references listing (id)
        on delete restrict,

    constraint uk_quote_listing_as_of
        unique (listing_id, as_of_ts),

    constraint ck_quote_price_non_negative
        check (price >= 0),

    constraint ck_quote_day_high_non_negative
        check (day_high is null or day_high >= 0),

    constraint ck_quote_day_low_non_negative
        check (day_low is null or day_low >= 0),

    constraint ck_quote_52w_high_non_negative
        check (fifty_two_week_high is null or fifty_two_week_high >= 0),

    constraint ck_quote_52w_low_non_negative
        check (fifty_two_week_low is null or fifty_two_week_low >= 0),

    constraint ck_quote_day_range
        check (day_low is null or day_high is null or day_low <= day_high),

    constraint ck_quote_52w_range
        check (
            fifty_two_week_low is null
            or fifty_two_week_high is null
            or fifty_two_week_low <= fifty_two_week_high),

    constraint ck_quote_change_percent_min
        check (change_percent >= -1)
);

-- financial report
create table financial_report
(
    id bigint generated always as identity,

    corporate_id bigint not null,
    report_date date not null,
    fiscal_year integer not null,
    period_type varchar(1) not null,
    currency varchar(3) not null,

    created_at timestamptz not null default statement_timestamp(),
    updated_at timestamptz not null default statement_timestamp(),

    constraint pk_financial_report
        primary key (id),

    constraint fk_financial_report_corporate
        foreign key (corporate_id)
        references corporate (id)
        on update restrict
        on delete cascade,

    constraint fk_financial_report_currency
        foreign key (currency)
        references currency (code)
        on update restrict
        on delete restrict,

    constraint uk_financial_report_corporate_period_date
        unique (corporate_id, period_type, report_date),

    constraint ck_financial_report_fiscal_year_positive
        check (fiscal_year > 0),

    constraint ck_financial_report_period_type
        check (period_type in ('Y', 'Q'))
);

create trigger trigger_financial_report_set_updated_at
    before update
    on financial_report
    for each row
    execute function set_updated_at();

-- balance sheet
create table balance_sheet
(
    id bigint generated always as identity,

    financial_report_id bigint not null,

    accounts_receivable     numeric(19, 2),
    accounts_payable        numeric(19, 2),
    current_assets          numeric(19, 2),
    current_liabilities     numeric(19, 2),
    inventory               numeric(19, 2),
    non_current_assets      numeric(19, 2),
    non_current_liabilities numeric(19, 2),
    total_assets            numeric(19, 2),
    total_liabilities       numeric(19, 2),
    cash_and_equivalents    numeric(19, 2),
    total_debt              numeric(19, 2),
    net_debt                numeric(19, 2),
    long_term_debt          numeric(19, 2),
    stockholders_equity     numeric(19, 2),
    current_debt            numeric(19, 2),

    created_at timestamptz not null default statement_timestamp(),
    updated_at timestamptz not null default statement_timestamp(),

    constraint pk_balance_sheet
        primary key (id),

    constraint fk_balance_sheet_financial_report
        foreign key (financial_report_id)
        references financial_report (id)
        on update restrict
        on delete cascade,

    constraint uk_balance_sheet_financial_report
        unique (financial_report_id),

    constraint ck_balance_sheet_accounts_receivable_non_negative
        check (accounts_receivable is null or accounts_receivable >= 0),

    constraint ck_balance_sheet_accounts_payable_non_negative
        check (accounts_payable is null or accounts_payable >= 0),

    constraint ck_balance_sheet_current_assets_non_negative
        check (current_assets is null or current_assets >= 0),

    constraint ck_balance_sheet_current_liabilities_non_negative
        check (current_liabilities is null or current_liabilities >= 0),

    constraint ck_balance_sheet_inventory_non_negative
        check (inventory is null or inventory >= 0),

    constraint ck_balance_sheet_non_current_assets_non_negative
        check (non_current_assets is null or non_current_assets >= 0),

    constraint ck_balance_sheet_non_current_liabilities_non_negative
        check (non_current_liabilities is null or non_current_liabilities >= 0),

    constraint ck_balance_sheet_total_assets_non_negative
        check (total_assets is null or total_assets >= 0),

    constraint ck_balance_sheet_total_liabilities_non_negative
        check (total_liabilities is null or total_liabilities >= 0),

    constraint ck_balance_sheet_cash_and_equivalents_non_negative
        check (cash_and_equivalents is null or cash_and_equivalents >= 0),

    constraint ck_balance_sheet_total_debt_non_negative
        check (total_debt is null or total_debt >= 0),

    constraint ck_balance_sheet_long_term_debt_non_negative
        check (long_term_debt is null or long_term_debt >= 0),

    constraint ck_balance_sheet_current_debt_non_negative
        check (current_debt is null or current_debt >= 0)
);

create trigger trigger_balance_sheet_set_updated_at
    before update
    on balance_sheet
    for each row
    execute function set_updated_at();

-- income statement
create table income_statement
(
    id bigint generated always as identity,

    financial_report_id bigint not null,

    revenue             numeric(19, 2),
    ebit                numeric(19, 2),
    ebitda              numeric(19, 2),
    net_income          numeric(19, 2),
    operating_expenses  numeric(19, 2),
    cost_of_revenue     numeric(19, 2),
    interest_expenses   numeric(19, 2),
    interest_income     numeric(19, 2),
    gross_profit        numeric(19, 2),
    pretax_income       numeric(19, 2),
    tax_provision       numeric(19, 2),
    diluted_eps         numeric(19, 4),

    created_at timestamptz not null default statement_timestamp(),
    updated_at timestamptz not null default statement_timestamp(),

    constraint pk_income_statement
        primary key (id),

    constraint fk_income_statement_financial_report
        foreign key (financial_report_id)
        references financial_report (id)
        on update restrict
        on delete cascade,

    constraint uk_income_statement_financial_report
        unique (financial_report_id),

    constraint ck_income_statement_operating_expenses_non_negative
        check (operating_expenses is null or operating_expenses >= 0),

    constraint ck_income_statement_cost_of_revenue_non_negative
        check (cost_of_revenue is null or cost_of_revenue >= 0),

    constraint ck_income_statement_interest_expenses_non_negative
        check (interest_expenses is null or interest_expenses >= 0),

    constraint ck_income_statement_interest_income_non_negative
        check (interest_income is null or interest_income >= 0)
);

create trigger trigger_income_statement_set_updated_at
    before update
    on income_statement
    for each row
    execute function set_updated_at();

-- cash flow statement
create table cash_flow_statement
(
    id bigint generated always as identity,

    financial_report_id bigint not null,

    operating_cash_flow numeric(19, 2),
    capex               numeric(19, 2),
    free_cash_flow      numeric(19, 2),
    stock_issuance      numeric(19, 2),
    cash_dividends_paid numeric(19, 2),

    created_at timestamptz not null default statement_timestamp(),
    updated_at timestamptz not null default statement_timestamp(),

    constraint pk_cash_flow_statement
        primary key (id),

    constraint fk_cash_flow_statement_financial_report
        foreign key (financial_report_id)
        references financial_report (id)
        on update restrict
        on delete cascade,

    constraint uk_cash_flow_statement_financial_report
        unique (financial_report_id),

    constraint ck_cash_flow_statement_stock_issuance_non_negative
        check (stock_issuance is null or stock_issuance >= 0),

    constraint ck_cash_flow_statement_cash_dividends_paid_non_negative
        check (cash_dividends_paid is null or cash_dividends_paid >= 0),

    constraint ck_cash_flow_statement_capex_non_negative
        check (capex is null or capex >= 0)
);

create trigger trigger_cash_flow_statement_set_updated_at
    before update
    on cash_flow_statement
    for each row
    execute function set_updated_at();

-- dividend
create table dividend
(
    id bigint generated always as identity,

    instrument_id bigint not null,
    currency varchar(3) not null,

    ex_date         date not null,

    rate            numeric(27, 12) not null,
    payout_ratio    numeric(9, 6),

    created_at timestamptz not null default statement_timestamp(),
    updated_at timestamptz not null default statement_timestamp(),

    constraint pk_dividend
        primary key (id),

    constraint fk_dividend_instrument
        foreign key (instrument_id)
        references instrument (id)
        on update restrict
        on delete cascade,

    constraint fk_dividend_currency
        foreign key (currency)
        references currency (code)
        on update restrict
        on delete restrict,

    constraint uk_dividend_instrument_ex_date_currency
        unique (instrument_id, ex_date, currency),

    constraint ck_dividend_rate_positive
        check (rate > 0)
);

create trigger trigger_dividend_set_updated_at
    before update
    on dividend
    for each row
    execute function set_updated_at();

-- universe_listing
create table universe_listing
(
    id bigint generated always as identity,

    ticker varchar(32) not null,
    exchange_id bigint not null,
    currency varchar(3) not null,
    isin varchar(12) not null,
    identity_changed_at timestamptz,

    created_at timestamptz not null default statement_timestamp(),
    updated_at timestamptz not null default statement_timestamp(),

    constraint pk_universe_listing
        primary key (id),

    constraint uk_universe_listing_exchange_ticker
        unique (exchange_id, ticker),

    constraint fk_universe_listing_exchange
        foreign key (exchange_id)
        references exchange (id)
        on update restrict
        on delete restrict,

    constraint fk_universe_listing_currency
        foreign key (currency)
        references currency (code)
        on update restrict
        on delete restrict,

    constraint ck_universe_listing_ticker_not_blank
        check (btrim(ticker) <> ''),

    constraint ck_universe_listing_ticker_trimmed
        check (btrim(ticker) = ticker),

    constraint ck_universe_listing_ticker_upper
        check (ticker = upper(ticker)),

    constraint ck_universe_listing_isin_format
        check (isin ~ '^[A-Z]{2}[A-Z0-9]{9}[0-9]$')
);

create index idx_universe_listing_isin
    on universe_listing(isin);
create trigger trigger_universe_listing_set_updated_at
    before update
    on universe_listing
    for each row
    execute function set_updated_at();

create function set_universe_listing_identity_changed_at() returns trigger
language plpgsql as $$
begin
    new.identity_changed_at := statement_timestamp();
    return new;
end;
$$;

create trigger trigger_universe_listing_identity_changed_at
    before update of isin on universe_listing
    for each row when (old.isin is distinct from new.isin)
    execute function set_universe_listing_identity_changed_at();

-- provider_market
create table provider_market
(
    id bigint generated always as identity,
    provider_id bigint not null,
    code varchar(32) not null,

    constraint pk_provider_market
        primary key (id),

    constraint uk_provider_market_provider_code
        unique (provider_id, code),

    constraint fk_provider_market_provider
        foreign key (provider_id)
        references provider (id)
        on delete restrict,

    constraint ck_provider_market_code_not_blank
        check (btrim(code) <> ''),

    constraint ck_provider_market_code_trimmed
        check (btrim(code) = code),

    constraint ck_provider_market_code_upper
        check (upper(code) = code)
);

-- provider_market_exchange
create table provider_market_exchange
(
    provider_market_id bigint not null,
    exchange_id bigint not null,

    constraint pk_provider_market_exchange
        primary key (provider_market_id, exchange_id),

    constraint fk_provider_market_exchange_provider_market
        foreign key (provider_market_id)
        references provider_market (id)
        on delete cascade,

    constraint fk_provider_market_exchange_exchange
        foreign key (exchange_id)
        references exchange (id)
        on delete restrict

);

create index idx_provider_market_exchange_exchange
    on provider_market_exchange (exchange_id);

-- universe discovery task
create table universe_discovery_task
(
    id bigint generated always as identity,
    provider_market_id bigint not null,
    last_attempted_at timestamptz,
    last_success_at timestamptz,
    next_run_at timestamptz not null default current_timestamp,
    lease_until timestamptz,
    claim_version bigint not null default 0,

    constraint pk_universe_discovery_task
        primary key (id),

    constraint uk_universe_discovery_task_provider_market
        unique (provider_market_id),

    constraint fk_universe_discovery_task_provider_market
        foreign key (provider_market_id)
            references provider_market(id)
            on delete restrict,

    constraint ck_universe_discovery_task_claim_version_positive
        check (claim_version >= 0),

    constraint ck_universe_discovery_task_lease_requires_attempt
        check (lease_until is null or (last_attempted_at is not null and claim_version >= 0))
);

create index idx_universe_discovery_task_due
    on universe_discovery_task (
                                next_run_at,
                                last_attempted_at asc nulls first,
                                id
        );

-- corporate snapshot task
create table corporate_snapshot_task
(
    id bigint generated always as identity,

    exchange_id bigint not null,
    ticker varchar(32) not null,

    last_attempted_at timestamptz,
    last_success_at timestamptz,
    next_run_at timestamptz not null default current_timestamp,
    lease_until timestamptz,
    claim_version bigint not null default 0,

    constraint pk_corporate_snapshot_task
        primary key (id),

    constraint uk_corporate_snapshot_task_exchange_ticker
        unique (exchange_id, ticker),

    constraint fk_corporate_snapshot_task_exchange
        foreign key (exchange_id)
        references exchange (id)
        on delete restrict,

    constraint ck_corporate_snapshot_task_ticker_not_blank
        check (btrim(ticker) <> ''),

    constraint ck_corporate_snapshot_task_ticker_trimmed
        check (btrim(ticker) = ticker),

    constraint ck_corporate_snapshot_task_ticker_upper
        check (ticker = upper(ticker)),

    constraint ck_corporate_snapshot_task_claim_version
        check (claim_version >= 0),

    constraint ck_corporate_snapshot_task_success_requires_attempt
        check (last_success_at is null or last_attempted_at is not null),

    constraint ck_corporate_snapshot_task_lease_requires_attempt
        check (
            lease_until is null
            or (last_attempted_at is not null and claim_version > 0)
        )
);

create index idx_corporate_snapshot_task_due
    on corporate_snapshot_task (next_run_at, last_attempted_at asc nulls first, id);

-- corporate financials task
create table corporate_financials_task
(
    id bigint not null generated always as identity,

    corporate_id bigint not null,

    last_attempted_at timestamptz,
    last_success_at timestamptz,
    next_run_at timestamptz not null default current_timestamp,
    lease_until timestamptz,
    claim_version bigint not null default 0,

    constraint pk_corporate_financials_task
        primary key (id),

    constraint uk_corporate_financials_task_corporate
        unique (corporate_id),

    constraint fk_corporate_financials_task_corporate
        foreign key (corporate_id)
        references corporate(id)
        on delete restrict,

    constraint ck_corporate_financials_task_claim_version
        check (claim_version >= 0),

    constraint ck_corporate_financials_task_success_requires_attempt
        check (last_success_at is null or last_attempted_at is not null),

    constraint ck_corporate_financials_task_lease_requires_attempt
        check (
            lease_until is null
            or (last_attempted_at is not null and claim_version > 0)
        )
);

create index idx_corporate_financials_task_due
    on corporate_financials_task (next_run_at, last_attempted_at asc nulls first, id);

