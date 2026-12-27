import * as React from "react";
import { cn } from "@/shared/lib/utils";
import { Tabs as TabsPrimitive } from "radix-ui";

function Tabs({ className, orientation = "horizontal", ...props }: React.ComponentProps<typeof TabsPrimitive.Root>) {
  return (
    <TabsPrimitive.Root
      data-slot="tabs"
      data-orientation={orientation}
      orientation={orientation}
      className={cn(
        "group/tabs flex gap-2 data-[orientation=horizontal]:flex-col",
        className,
        // in a dialog that fills a phone's screen the tabs stay and the content below them scrolls
        "max-md:group-data-[phone=screen]/dialog:min-h-0 max-md:group-data-[phone=screen]/dialog:flex-1 max-md:group-data-[phone=screen]/dialog:gap-3",
      )}
      {...props}
    />
  );
}

function TabsList({ className, ...props }: React.ComponentProps<typeof TabsPrimitive.List>) {
  return (
    <TabsPrimitive.List
      data-slot="tabs-list"
      className={cn(
        "bg-ink flex w-full gap-1 rounded-xl p-1 max-md:group-data-[phone=screen]/dialog:mx-4 max-md:group-data-[phone=screen]/dialog:w-auto max-md:group-data-[phone=screen]/dialog:shrink-0",
        className,
      )}
      {...props}
    />
  );
}

function TabsTrigger({ className, ...props }: React.ComponentProps<typeof TabsPrimitive.Trigger>) {
  return (
    <TabsPrimitive.Trigger
      data-slot="tabs-trigger"
      className={cn(
        "text-muted-foreground hover:text-foreground focus-visible:ring-ring/60 data-[state=active]:bg-primary data-[state=active]:text-primary-foreground inline-flex h-10 flex-1 items-center justify-center gap-1.5 rounded-md px-2 text-sm font-bold whitespace-nowrap transition-all outline-none focus-visible:ring-[3px] disabled:pointer-events-none disabled:opacity-50 max-md:h-11 [&_svg]:pointer-events-none [&_svg]:shrink-0 [&_svg:not([class*='size-'])]:size-4",
        className,
      )}
      {...props}
    />
  );
}

function TabsContent({ className, ...props }: React.ComponentProps<typeof TabsPrimitive.Content>) {
  return (
    <TabsPrimitive.Content
      data-slot="tabs-content"
      className={cn(
        "flex-1 outline-none max-md:group-data-[phone=screen]/dialog:min-h-0 max-md:group-data-[phone=screen]/dialog:flex-col max-md:group-data-[phone=screen]/dialog:overflow-y-auto max-md:group-data-[phone=screen]/dialog:px-4 max-md:group-data-[phone=screen]/dialog:pt-2 max-md:group-data-[phone=screen]/dialog:data-[state=active]:flex",
        className,
      )}
      {...props}
    />
  );
}

export { Tabs, TabsList, TabsTrigger, TabsContent };
