package dev.stickfixture;

import dev.stick.template.TemplateExtensions;

final class FixtureTemplates {
    private FixtureTemplates() {}
    static final TemplateExtensions STUDIO=TemplateExtensions.builder()
        .function("fixture::status_label",2,args->Boolean.TRUE.equals(args.get(0)) ? "NEEDS REVIEW"
            : Boolean.TRUE.equals(args.get(1)) ? "DRAFT" : "SAVED")
        .filter("fixture::with_unit",1,args->args.getFirst()+" "+args.get(1))
        .test("fixture::ready",0,args->Boolean.TRUE.equals(args.getFirst()))
        .build();
}
