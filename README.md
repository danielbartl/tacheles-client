# Tacheles Client

Records what happened in your application, such as "invoice approved" or "export finished", so that [Tacheles](https://tacheleshq.com) can show which features your customers use.

- **Your events stay with you.** They go into your own PostgreSQL or MongoDB, or to your own code. This library sends nothing to anyone else.
- **An open standard.** Every event follows [CloudEvents](https://cloudevents.io), so other programs can read it too.
- **It fits your database.** With PostgreSQL, an action and its event are stored together or not at all. With MongoDB, events are stored in the background, so your users don't wait.

## What Tacheles shows you

This library only records events. Tacheles turns them into answers for the people who decide what to build next:

<table>
  <tr>
    <th width="33%">Did the release reach its goal?</th>
    <th width="33%">Which customers are quietly leaving?</th>
    <th width="33%">Where do customers give up?</th>
  </tr>
  <tr>
    <td valign="top"><img src="docs/goal.webp" alt="A curve of the customers who used abandoned cart emails since a change. It passes the goal of 80 customers on 11 November and ends at 97."></td>
    <td valign="top"><img src="docs/risk.webp" alt="3 of 209 regular customers are at risk. Blanda Flowers had 96 events, was 392, and no longer uses five features. Schumm Lamps had 54, was 233."></td>
    <td valign="top"><img src="docs/steps.webp" alt="49 of 167 customers, 29 percent, did all steps within 30 days. 167 imported products, 70 of them used AI product texts, and 49 created discount codes after that. Most stopped after the product import: 61 customers."></td>
  </tr>
</table>

It runs on your own servers and reads your events with an account that can't change anything. **[Try the demo](https://demo.tacheleshq.com)** with an invented shop platform, or read more at [tacheleshq.com](https://tacheleshq.com).

The library is free and open source. Tacheles itself is a commercial product, and you don't need it to use the library.

## Do you need it?

Not if your application already stores who did what and when. Tacheles can read existing events. You can also write events without this library, because any program that follows the standard will do.

## Spring Boot

> The first version, 0.1.0, is not on Maven Central yet. It follows soon.

```xml
<dependency>
    <groupId>dev.jbaby.tacheles</groupId>
    <artifactId>tacheles-spring-boot-starter</artifactId>
    <version>0.1.0</version>
</dependency>
```

Nothing is stored until you turn it on. Choose one of the two databases:

### PostgreSQL

The events go into the database that your application already uses. Create this table, for example with Flyway or Liquibase:

```sql
create table tacheles_events (
    source text not null,
    event_id text not null,
    event_type text not null,
    happened_at timestamptz not null,
    customer_id text,
    user_id text,
    application_version text,
    primary key (source, event_id)
);

create index tacheles_events_time on tacheles_events (happened_at);
```

```properties
tacheles.client.enabled=true
tacheles.client.table=tacheles_events
```

**An event belongs to the transaction in which you record it.** If the transaction fails, there is no event. If the event can't be stored, the transaction fails too. That's why the application checks the table when it starts. In a transaction that only reads, or without one, the event is stored at once.

The [sample](sample/postgresql/src/main/java/dev/jbaby/tacheles/sample/postgresql) uses JPA. It works the same way with JDBC.

### MongoDB

Create the index that refuses a second copy of an event, and use an account that may only insert into this collection:

```js
db.events.createIndex({source: 1, id: 1}, {unique: true})
```

Add `org.mongodb:mongodb-driver-sync` if your application doesn't use MongoDB yet. Then set:

```properties
tacheles.client.enabled=true
tacheles.client.uri=${EVENTS_URI}
tacheles.client.collection=events
```

The starter uses its own connection and leaves the MongoDB client of your application alone. The events are stored in the background. If the database is down, your application goes on, and the log says how many events were lost. The [sample](sample/src/main/java/dev/jbaby/tacheles/sample) is a small application that you can run.

### Record events

Record an event after the action has succeeded:

```java
@Service
class Invoices {

    private static final EventSource INVOICES = new EventSource("/invoices");
    private static final EventType APPROVED = new EventType("invoice.approved");

    private final TachelesClient tacheles;

    Invoices(TachelesClient tacheles) {
        this.tacheles = tacheles;
    }

    @Transactional
    public void approve(Invoice invoice, User user) {
        // … approve the invoice, then:
        tacheles.event(INVOICES, APPROVED)
            .id(new EventId("approval-" + invoice.number()))
            .customer(new EventCustomer(user.customerId()))
            .user(new EventUser(user.id()))
            .record();
    }
}
```

Every value has a type of its own, so the compiler notices when the customer and the user are mixed up. Only the source and the type are required.

| Value | Meaning |
| --- | --- |
| `EventSource` | The part of your application |
| `EventType` | What happened |
| `EventId` | Identifies the event together with the source. Use one you already have, so that an event sent twice counts once. Without one, it gets a random ID |
| `EventCustomer`, `EventUser` | The customer and the user. Use IDs rather than names or email addresses |
| `ApplicationVersion` | The version of your application |
| `time(…)` | When it happened. Without it, the moment of recording |

A blank value is refused with an exception. If a customer or a user can be missing, for example for an administrator, use `EventCustomer.ofNullable(…)`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `tacheles.client.enabled` | `false` | Whether events are stored |
| `tacheles.client.table` | | PostgreSQL: the table for the events |
| `tacheles.client.uri` | | MongoDB: connection string that names the database. It holds the password, so supply it as a secret |
| `tacheles.client.collection` | | MongoDB: collection for the events |
| `tacheles.client.queue-capacity` | `1000` | MongoDB: how many events may wait. Further ones are lost and counted |
| `tacheles.client.timeout` | `5s` | MongoDB: how long storing an event may take, and how long the application waits for queued events when it stops |

## Plain Java

Use `dev.jbaby.tacheles:tacheles-client` and add the driver of your database yourself.

**PostgreSQL**, with your `DataSource`:

```java
var tacheles = new TachelesClient(new JdbcEventPublisher(dataSource, "tacheles_events"));
tacheles.event(new EventSource("/invoices"), new EventType("invoice.approved"))
    .customer(new EventCustomer("10044")).user(new EventUser("17")).record();
```

Each event is stored at once. To store it in your own transaction, pass your connection: `new TachelesClient(event -> publisher.publish(connection, event))`.

**MongoDB:**

```java
var store = MongoEventPublisher.connect(uri, "events", Duration.ofSeconds(5));
try (var publisher = new BackgroundPublisher(store, 1000, Duration.ofSeconds(5))) {
    var tacheles = new TachelesClient(publisher);
    tacheles.event(new EventSource("/invoices"), new EventType("invoice.approved"))
        .customer(new EventCustomer("10044")).user(new EventUser("17")).record();
}
```

## Another database

Implement `EventPublisher`, which has one method. In Spring Boot, declare it as a bean, and it replaces the built-in ones.

## The official SDK of CloudEvents

If you already build events with the [Java SDK of CloudEvents](https://github.com/cloudevents/sdk-java), pass them to `CloudEventClient`. Name the customer and the user in the extensions `tenantid` and `actorid`. The data of the event is not stored.

## Good to know

- **With MongoDB, delivery is best effort.** Events can be lost when the process ends suddenly or the database is away for long.
- **After a commit:** if you record an event in a listener that runs after the commit, such as `@TransactionalEventListener`, give it a transaction of its own with `REQUIRES_NEW`. Spring recommends this for everything that such a listener stores.
- **Reading with Tacheles:** the PostgreSQL table has the names that Tacheles expects, so it needs no view. Give Tacheles an account that may only read this table.
- **Personal data:** store IDs instead of names, and leave out what nobody needs.

| Tacheles Client | Java | Spring Boot |
| --- | --- | --- |
| 0.1 | 17 or later | 3.5 and 4.2 |

Until version 1.0, names can still change between versions.

## Questions and problems

Please [open an issue](https://github.com/danielbartl/tacheles-client/issues). I answer when I have time. Report a security problem to hello@danielbartl.com instead, so that it isn't public before it's fixed.

## Build it

`mvn verify` needs Java 17 and Docker, because the tests use a real PostgreSQL and a real MongoDB.

[Apache License 2.0](LICENSE). The name Tacheles is not part of the license.
